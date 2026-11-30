import { defineConfig } from '@playwright/test';
import base from './playwright.config';
// Recorrido de todas las pantallas del rediseño (V2-UI E6): celular 390×844, estrecho 360×740 y escritorio 1440×900.
export default defineConfig({
  ...base,
  testMatch: '**/v2-ui-rediseno.spec.ts',
  reporter: [['list']],
  projects: [
    { name: 'celular', use: { browserName: 'chromium', viewport: { width: 390, height: 844 } } },
    { name: 'estrecho', use: { browserName: 'chromium', viewport: { width: 360, height: 740 } } },
    {
      name: 'escritorio',
      use: { browserName: 'chromium', viewport: { width: 1440, height: 900 } },
    },
  ],
});
