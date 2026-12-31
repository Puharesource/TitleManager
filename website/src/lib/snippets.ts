import { version } from "../generated/bukkit-api.json"
import type { Language } from "./syntax"

const coordinate = "dev.tarkan.titlemanager:titlemanager-bukkit-api:" + version
const repository = "https://repo.tarkan.dev"
export const buildSamples: { lang: Language; source: string; name: string }[] = [
  {
    lang: "kotlin",
    name: "Gradle Kotlin DSL",
    source: `// build.gradle.kts
repositories {
    maven("${repository}")
}

dependencies {
    compileOnly("${coordinate}")
}`,
  },
  {
    lang: "groovy",
    name: "Gradle Groovy DSL",
    source: `// build.gradle
repositories {
    maven { url = uri('${repository}') }
}

dependencies {
    compileOnly '${coordinate}'
}`,
  },
  {
    lang: "xml",
    name: "Maven",
    source: `<!-- pom.xml -->
<repositories>
    <repository>
        <id>titlemanager</id>
        <url>${repository}</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>dev.tarkan.titlemanager</groupId>
        <artifactId>titlemanager-bukkit-api</artifactId>
        <version>${version}</version>
        <scope>provided</scope>
    </dependency>
</dependencies>`,
  },
]
export function languageSamples(java: string, kotlin: string) {
  return [
    {
      lang: "java" as const,
      name: "Java",
      source: java,
    },
    {
      lang: "kotlin" as const,
      name: "Kotlin",
      source: kotlin,
    },
  ]
}
export function serviceSamples(plugin = "plugin") {
  const imports = "import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices"
  const service = `api = TitleManagerServices.requireFor(${plugin})`
  return languageSamples(imports + ";\n\nvar " + service + ";", imports + "\n\nval " + service)
}
