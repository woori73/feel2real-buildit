ARG PLAYWRIGHT_IMAGE
FROM ${PLAYWRIGHT_IMAGE}
WORKDIR /app
ENV NODE_ENV=production PLAYWRIGHT_BROWSERS_PATH=/ms-playwright
COPY package.json package-lock.json ./
RUN npm ci --omit=dev --no-audit --no-fund
COPY api.mjs run.mjs sites.mjs worker.mjs ./
VOLUME /tmp
USER pwuser
CMD ["node", "run.mjs"]
