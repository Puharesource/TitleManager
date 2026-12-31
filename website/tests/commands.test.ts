import { expect, test } from "vite-plus/test"
import { commandActions, commandPages } from "../src/lib/commands"

test("the command reference teaches one path per operation and preserves the grant for each", () => {
  const commands = new Map(commandActions.map((action) => [action.command, action]))
  expect(commands.size).toBe(commandActions.length)
  for (const family of ["title", "actionbar", "bossbar"]) {
    expect(commands.get("/tm " + family + " send")?.permission).toBe(
      "titlemanager.command." + family + ".message",
    )
    expect(commands.has("/tm " + family + " broadcast")).toBe(true)
    expect(commands.has("/tm " + family + " message")).toBe(false)
    expect(commands.has("/tm " + family + " toggle")).toBe(false)
  }
  expect(commands.get("/tm announce preview")?.playerOnly).toBe(true)
  expect(commands.get("/tm announce send")?.playerOnly).toBe(false)
  const choices = commandPages.find((page) => page.name === "toggle")?.actions
  expect(choices?.length).toBe(6)
  expect(choices?.every((choice) => choice.playerOnly)).toBe(true)
  for (const target of ["welcome-actionbar", "background-actionbar"]) {
    expect(commands.get("/tm toggle " + target)?.permission).toBe(
      "titlemanager.command.actionbar.toggle",
    )
  }
})
