# Etape 1 : build de l'appli Vue (Vite)
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# Etape 2 : nginx sert le build et les videos (dossier a monter en volume)
FROM nginx:stable-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
# Points de montage des videos, ex :
#   -v /var/lib/motion/jours:/usr/share/nginx/videos:ro
#   -v /var/lib/camera-foyer/gardees:/usr/share/nginx/gardees:ro
#   -v /var/lib/camera-foyer/perso:/usr/share/nginx/perso:ro
RUN mkdir -p /usr/share/nginx/videos /usr/share/nginx/gardees /usr/share/nginx/perso
EXPOSE 80
