const { defineConfig } = require('@playwright/test');
module.exports = defineConfig({
  testDir: '.', testMatch: '*.spec.js', workers: 1, timeout: 60000,
  use: { timezoneId: 'Asia/Seoul', baseURL: process.env.F2R_E2E_BASE_URL || 'http://localhost:8080', browserName: 'chromium',
    launchOptions: { executablePath: process.env.CHROMIUM_PATH || '/usr/bin/chromium', args: ['--no-sandbox'] },
    trace: 'retain-on-failure', screenshot: 'only-on-failure' },
  reporter: [['list'], ['json', { outputFile: 'results.json' }]]
});
