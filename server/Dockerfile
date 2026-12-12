FROM node:22-bookworm-slim

WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends \
    python3 make g++ git ca-certificates \
    && rm -rf /var/lib/apt/lists/*

COPY package*.json ./
RUN npm install --omit=dev || npm install

COPY tsconfig.json ./
COPY src ./src

RUN npm install --no-save typescript @types/node @types/express @types/cors @types/bcrypt @types/jsonwebtoken @types/multer @types/pg @types/ws \
    && npm run build \
    && npm prune --omit=dev || true

ENV NODE_ENV=production
EXPOSE 3000

CMD ["npm", "start"]
