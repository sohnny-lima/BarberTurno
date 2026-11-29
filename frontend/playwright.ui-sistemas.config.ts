import { defineConfig } from '@playwright/test';
import base from './playwright.config';
// Capturas de comparación de las propuestas A, B y C (V2-UI E5): celular 390×844 y escritorio 1440×900, solo Chromium.
export default defineConfig({
  ...base,
  testMatch: '**/v2-ui-sistemas.spec.ts',
  reporter: [['list']],
  projects: [
    { name: 'celular', use: { browserName: 'chromium', viewport: { width: 390, height: 844 } } },
    {
      name: 'escritorio',
      use: { browserName: 'chromium', viewport: { width: 1440, height: 900 } },
    },
  ],
});
