import { resolve } from "node:path";
import { defineConfig } from "vite";

export default defineConfig({
  resolve: {
    alias: {
      "@titlemanager/core": resolve(import.meta.dirname, ".generated/titlemanager-core"),
    },
  },
});
