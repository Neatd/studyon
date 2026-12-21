# ---- build ----
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# ---- serve ----
FROM nginx:1.31-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
# /etc/nginx/templates/*.template → 시작할 때 envsubst 결과가 NGINX_ENVSUBST_OUTPUT_DIR 에 생긴다
COPY nginx/security-headers.conf.template /etc/nginx/templates/security-headers.conf.template
ENV NGINX_ENVSUBST_OUTPUT_DIR=/etc/nginx/snippets \
    CSP_CONNECT_EXTRA="ws://localhost:7880 http://localhost:7880"
RUN mkdir -p /etc/nginx/snippets
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
