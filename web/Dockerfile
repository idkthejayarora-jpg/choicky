# Static download page for Choicky. Railway builds this from the repo root
# (see railway.json); the Android app itself is built by GitHub Actions.
FROM nginx:1.27-alpine
ENV PORT=8080
COPY web/nginx.conf.template /etc/nginx/templates/default.conf.template
COPY web/site/ /usr/share/nginx/html/
COPY app/src/main/res/font/ /usr/share/nginx/html/fonts/
EXPOSE 8080
