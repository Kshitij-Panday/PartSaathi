import react from "@vitejs/plugin-react";
import { defineConfig, loadEnv } from "vite";

export default defineConfig(({ mode }) => {
  if (mode === "render") {
    const { VITE_API } = loadEnv(mode, process.cwd(), "VITE_");
    const api = URL.canParse(VITE_API) && new URL(VITE_API);
    if (!api || api.protocol !== "https:" || api.origin !== VITE_API.replace(/\/$/, "")
        || /^(localhost|127\.|\[::1\])/i.test(api.hostname)) {
      throw new Error("Set VITE_API to the public HTTPS backend origin before building for Render.");
    }
  }

  return {
    plugins: [react()],
    optimizeDeps: {
      exclude: ["@paddleocr/paddleocr-js"],
      include: ["js-yaml", "clipper-lib", "@techstark/opencv-js"],
    },
  };
});
