FROM node:20-alpine AS build
WORKDIR /app
COPY package.json package-lock.json* ./
RUN npm install
COPY . .
RUN npm run build

FROM nginx:1.27-alpine
ENV PORT=80 \
    NGINX_RESOLVER=127.0.0.11 \
    CORE_API_UPSTREAM=http://core-api:8080 \
    GATEWAY_UPSTREAM=http://realtime-gateway:4000 \
    CORE_API_HOST_HEADER=\$host \
    GATEWAY_HOST_HEADER=\$host
COPY nginx.conf /etc/nginx/templates/default.conf.template
COPY docker-entrypoint.sh /queueease-entrypoint.sh
RUN chmod +x /queueease-entrypoint.sh
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
ENTRYPOINT ["/queueease-entrypoint.sh"]
CMD ["nginx", "-g", "daemon off;"]
