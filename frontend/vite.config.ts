import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss(), {
    name: 'release-revision',
    generateBundle() {
      this.emitFile({type:'asset',fileName:'release.json',source:JSON.stringify({revision:process.env.VERCEL_GIT_COMMIT_SHA ?? 'local'})})
    },
  }],
  server: {
    proxy: {
      '/api': process.env.LEGATUM_API_URL ?? 'http://localhost:8080',
    },
  },
})
