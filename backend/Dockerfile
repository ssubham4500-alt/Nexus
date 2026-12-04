FROM node:22-slim

WORKDIR /app

COPY backend/package*.json ./backend/
RUN cd backend && npm ci

COPY backend/ ./backend/
RUN cd backend && npm run build

RUN mkdir -p /app/data

ENV NODE_ENV=production
ENV PORT=8080
ENV NEXUS_DB_PATH=/app/data/nexus_index.db

EXPOSE 8080

CMD ["node", "backend/dist/index.js"]
