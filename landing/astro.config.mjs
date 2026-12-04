// @ts-check
import { defineConfig, fontProviders } from "astro/config";

// Salida estática: el sitio no necesita servidor (destino previsto: Cloudflare).
// SITE_URL se define al desplegar; con él, Open Graph usa direcciones absolutas.
export default defineConfig({
  output: "static",
  site: process.env.SITE_URL || undefined,
  trailingSlash: "ignore",
  build: { format: "directory" },
  fonts: [
    {
      provider: fontProviders.fontsource(),
      name: "Manrope",
      cssVariable: "--font-manrope",
      weights: [400, 500, 600, 700, 800],
      styles: ["normal"],
      subsets: ["latin"],
      display: "swap",
      fallbacks: ["system-ui", "sans-serif"],
    },
    {
      provider: fontProviders.fontsource(),
      name: "JetBrains Mono",
      cssVariable: "--font-mono",
      weights: [400, 500],
      styles: ["normal"],
      subsets: ["latin"],
      display: "swap",
      fallbacks: ["ui-monospace", "monospace"],
    },
  ],
});
