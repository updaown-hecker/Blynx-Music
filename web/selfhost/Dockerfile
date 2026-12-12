FROM node:24-bookworm-slim AS build
WORKDIR /src/web
COPY web/ ./
RUN npm install -g pnpm@12.11.2 && pnpm install --frozen-lockfile && pnpm --filter @opentune/extension icons && pnpm build:site

FROM node:24-bookworm-slim
RUN apt-get update && apt-get install -y --no-install-recommends python3 ca-certificates apksigner aapt default-jre-headless && rm -rf /var/lib/apt/lists/* && mkdir /data && chown node:node /data
WORKDIR /srv
COPY LICENSE ./
COPY web/selfhost/ web/selfhost/
COPY web/hosting/ web/hosting/
COPY --from=build /src/web/app/dist/ web/app/dist/
USER node
ENV HOST=0.0.0.0 PORT=8080 BLYNX_DATA=/data
EXPOSE 8080
CMD ["node", "web/selfhost/server.mjs"]
