import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

export default defineConfig({
  plugins: [react()],
  optimizeDeps: {
    exclude: ["@paddleocr/paddleocr-js"],
    include: ["js-yaml", "clipper-lib", "@techstark/opencv-js"],
  },
});
