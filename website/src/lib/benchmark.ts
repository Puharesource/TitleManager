export function benchmark([count, phase, ticks, plugin, paper]: string[]) {
  const values = plugin.split(" → ").map((x) => x.split("/").map(Number))
  const [avg, high] = values.at(-1)!
  return {
    mean: avg.toFixed(3) + " ms per tick",
    description: `Reviewed build 5469805 · ${count} players · ${phase} · ${ticks.split(" → ").at(-1)} ticks measured. The average used ${(avg * 2).toFixed(2)}% of a 50 ms tick.`,
    limits: `In the reviewed run, 99% of sampled ticks took at most ${high} ms of plugin time. The whole server’s 99th percentile was ${paper.split(" → ").at(-1)} ms.`,
    chart: values.map(([mean], i) => {
      const stage =
        i === values.length - 1 ? "Reviewed" : count.startsWith("100 ") ? "Pre-review" : "Original"
      return {
        mean,
        label: stage + " main thread milliseconds",
        text: stage + " · " + mean.toFixed(3) + " ms",
      }
    }),
  }
}
