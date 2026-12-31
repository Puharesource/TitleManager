import { releaseIndex } from "./src/lib/release-index"

await Bun.write("src/releases.json", JSON.stringify(await releaseIndex(), null, 2))
