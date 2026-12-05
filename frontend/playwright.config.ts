import { defineConfig } from '@playwright/test'
import { readdirSync } from 'node:fs'

const jar = readdirSync('../backend/target').find(name => name.endsWith('.jar'))
if (!jar || !process.env.DB_URL || !process.env.DB_PASSWORD)
  throw Error('Compile o backend e configure DB_URL, DB_USER e DB_PASSWORD para um PostgreSQL de testes.')

export default defineConfig({
  testDir: './e2e',
  timeout: 240_000,
  expect: { timeout: 15_000 },
  workers: 1,
  use: {
    actionTimeout: 60_000,
    baseURL: 'http://127.0.0.1:15173',
    launchOptions: { executablePath: process.env.LEGATUM_TEST_BROWSER },
  },
  webServer: [
    {
      command: 'java -jar ../backend/target/'+jar+' --server.port=18087 --server.address=127.0.0.1',
      env: { APP_ALLOWED_ORIGINS: 'http://127.0.0.1:15173' },
      url: 'http://127.0.0.1:18087/actuator/health',
      timeout: 240_000,
    },
    {
      command: 'pnpm exec vite --port 15173 --host 127.0.0.1 --strictPort --bypass-lock',
      url: 'http://127.0.0.1:15173',
      env: { LEGATUM_API_URL: 'http://127.0.0.1:18087' },
    },
  ],
})
