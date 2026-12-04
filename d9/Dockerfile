FROM node:24-alpine
RUN corepack enable
WORKDIR /app
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
RUN pnpm install --frozen-lockfile
COPY hardhat.config.ts tsconfig.json ./
COPY contracts ./contracts
COPY gateway ./gateway
RUN pnpm build
USER node
ENV D9_HOST=0.0.0.0
EXPOSE 8787
CMD ["node", "gateway/server.mjs"]
