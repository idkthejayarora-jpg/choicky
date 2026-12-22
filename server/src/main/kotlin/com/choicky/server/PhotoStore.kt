package com.choicky.server

import com.choicky.core.social.PhotoList
import com.choicky.core.social.SocialLimits
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Every uploaded photo is decoded and re-encoded as a fresh JPEG of at most
 * [SocialLimits.PHOTO_EDGE_MAX] pixels on its long side. The server never
 * serves bytes a user sent: the re-encode drops EXIF (and with it GPS
 * coordinates and camera details) and anything else hidden in the file.
 */
object Images {
    class Encoded(val bytes: ByteArray, val width: Int, val height: Int)

    private const val MAX_PIXELS = 50_000_000L

    fun normalize(input: ByteArray): Encoded {
        if (input.size > SocialLimits.PHOTO_BYTES_MAX) throw badRequest("That photo is too large. Use one under 8 MB.", "photo_too_large")
        val stream = ImageIO.createImageInputStream(ByteArrayInputStream(input)) ?: throw unreadable()
        val image = stream.use {
            val readers = ImageIO.getImageReaders(stream)
            if (!readers.hasNext()) throw unreadable()
            val reader = readers.next()
            try {
                reader.setInput(stream, true, true)
                val w = reader.getWidth(0)
                val h = reader.getHeight(0)
                // Checked before decoding, so a tiny file that claims huge dimensions can't exhaust memory.
                if (w.toLong() * h > MAX_PIXELS) throw badRequest("That photo is too large.", "photo_too_large")
                if (min(w, h) < SocialLimits.PHOTO_EDGE_MIN) {
                    throw badRequest("That photo is too small. Use one at least ${SocialLimits.PHOTO_EDGE_MIN} pixels across.", "photo_too_small")
                }
                runCatching { reader.read(0) }.getOrElse { throw unreadable() }
            } finally {
                reader.dispose()
            }
        }
        val scale = min(1.0, SocialLimits.PHOTO_EDGE_MAX / max(image.width, image.height).toDouble())
        val w = (image.width * scale).roundToInt()
        val h = (image.height * scale).roundToInt()
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        out.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            color = Color.WHITE
            fillRect(0, 0, w, h)
            drawImage(image, 0, 0, w, h, null)
            dispose()
        }
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        val bytes = ByteArrayOutputStream()
        try {
            ImageIO.createImageOutputStream(bytes).use { ios ->
                writer.output = ios
                val param = writer.defaultWriteParam.apply {
                    compressionMode = ImageWriteParam.MODE_EXPLICIT
                    compressionQuality = 0.85f
                }
                writer.write(null, IIOImage(out, null, null), param)
            }
        } finally {
            writer.dispose()
        }
        return Encoded(bytes.toByteArray(), w, h)
    }

    private fun unreadable() = badRequest("That file isn't a photo we can read. Use a JPEG or PNG.", "photo_unreadable")
}

class PhotoStore(private val db: Db) {
    fun upload(user: UUID, raw: ByteArray): PhotoList {
        val img = Images.normalize(raw)
        return db.tx {
            // Serialises uploads per user, so two at once can't both take the last slot.
            one("SELECT 1 FROM users WHERE id = ? FOR UPDATE", user) { 1 }
            val count = one("SELECT count(*) FROM photos WHERE user_id = ?", user) { it.getInt(1) } ?: 0
            if (count >= SocialLimits.PHOTOS_MAX) throw conflict("You have ${SocialLimits.PHOTOS_MAX} photos. Remove one first.", "too_many_photos")
            update(
                "INSERT INTO photos (user_id, position, data, width, height) VALUES (?, ?, ?, ?, ?)",
                user, count, img.bytes, img.width, img.height,
            )
            PhotoList(ids(user))
        }
    }

    fun delete(user: UUID, id: UUID): PhotoList = db.tx {
        if (!exists("SELECT 1 FROM photos WHERE id = ? AND user_id = ?", id, user)) throw notFound()
        val count = one("SELECT count(*) FROM photos WHERE user_id = ?", user) { it.getInt(1) } ?: 0
        val complete = exists("SELECT 1 FROM profiles WHERE user_id = ? AND looking_for IS NOT NULL", user)
        if (complete && count <= SocialLimits.PHOTOS_MIN) {
            throw conflict("Keep at least ${SocialLimits.PHOTOS_MIN} photos. Add another before removing this one.", "too_few_photos")
        }
        update("DELETE FROM photos WHERE id = ?", id)
        renumber(ids(user))
        PhotoList(ids(user))
    }

    fun reorder(user: UUID, order: List<String>): PhotoList = db.tx {
        val current = ids(user)
        if (order.sorted() != current.sorted()) throw badRequest("Send every photo once, in the new order.", "bad_order")
        renumber(order)
        PhotoList(ids(user))
    }

    /** The JPEG, if [viewer] may see its owner: themselves, or anyone neither has blocked. */
    fun bytes(viewer: UUID, id: UUID): ByteArray = db.tx {
        one(
            """SELECT ph.data FROM photos ph JOIN users u ON u.id = ph.user_id
               WHERE ph.id = ? AND u.suspended_at IS NULL AND (ph.user_id = ? OR NOT EXISTS (
                 SELECT 1 FROM blocks b WHERE (b.blocker = ? AND b.blocked = ph.user_id) OR (b.blocker = ph.user_id AND b.blocked = ?)))""",
            id, viewer, viewer, viewer,
        ) { it.getBytes(1) }
    } ?: throw notFound()

    private fun Tx.renumber(order: List<String>) {
        order.forEachIndexed { i, id -> update("UPDATE photos SET position = ? WHERE id = ?", i, UUID.fromString(id)) }
    }
}

/** A user's photo ids in display order. */
fun Tx.ids(user: UUID): List<String> =
    query("SELECT id FROM photos WHERE user_id = ? ORDER BY position, created_at", user) { it.uuid("id").toString() }

/** Photo ids for many users at once, each list in display order. */
fun Tx.photosFor(users: Collection<UUID>): Map<UUID, List<String>> {
    if (users.isEmpty()) return emptyMap()
    return query(
        "SELECT user_id, id FROM photos WHERE user_id = ANY(?::uuid[]) ORDER BY user_id, position, created_at",
        users.map { it.toString() },
    ) { it.uuid("user_id") to it.uuid("id").toString() }
        .groupBy({ it.first }, { it.second })
}
