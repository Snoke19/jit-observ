FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# Empty by default: the SPA calls /api on its own origin and nginx proxies it
# to BACKEND_URL, so any browser can reach the app without CORS setup.
ARG VITE_API_BASE_URL=""
RUN VITE_API_BASE_URL="$VITE_API_BASE_URL" npm run build
# Guards the one thing that silently breaks remote users: a baked-in localhost API URL.
RUN ! grep -q 'localhost:8080' dist/assets/*.js

FROM nginx:alpine
# Backend origin, no trailing slash: http://backend:8080 or http://10.0.0.5:8080.
ENV BACKEND_URL=http://host.docker.internal:8080
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
