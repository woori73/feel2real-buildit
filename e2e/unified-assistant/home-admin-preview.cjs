const { expect } = require('@playwright/test');

const origin = process.env.F2R_E2E_BASE_URL || 'http://localhost:8080';
const preview = '/admin/landing/preview';

async function signInForPreview(request) {
  const response = await request.post('/api/auth/login', {
    headers: { Origin: origin },
    data: {
      loginId: process.env.F2R_E2E_ADMIN_LOGIN || 'admin',
      password: process.env.F2R_E2E_ADMIN_PASSWORD || 'admin1234'
    }
  });
  expect(response.ok(), 'Local admin account is required for the legacy landing preview').toBeTruthy();
}

module.exports = { origin, preview, signInForPreview };
