FROM node:24-alpine

ARG BUILD_MODE=release

WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY . .
RUN if [ "$BUILD_MODE" = "debug" ]; then \
        npm run build -- --mode development --minify false --sourcemap; \
    else \
        npm run build -- --mode production; \
    fi

EXPOSE 4173

CMD ["npm", "run", "preview", "--", "--port", "4173"]
