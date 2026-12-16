import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { resolve } from "node:path";

export default defineConfig({
  plugins: [react()],
  publicDir: "static",
  resolve: {
    alias: {
      "@titlemanager/core": resolve(import.meta.dirname, ".generated/titlemanager-core"),
      "@site": import.meta.dirname,
    },
  },
  build: {
    outDir: "vite-dist",
    emptyOutDir: true,
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [
            { name: "react", test: /node_modules\/(?:react|react-dom)\// },
            { name: "titlemanager-core", test: /\.generated\/titlemanager-core\// },
          ],
        },
      },
    },
  },
});
