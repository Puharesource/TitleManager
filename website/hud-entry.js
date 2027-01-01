import client from "../testing/hud-client/build/compileSync/js/main/productionExecutable/kotlin/TitleManager-testing-hud-client.js"
const { api, engine, hud } = client.dev.tarkan.titlemanager
export const { Gradient, parseColorRgb } = engine.color
export const core = api.TitleManagerCoreApi
export const NamedGradient = api.NamedGradient
export const HudPreview = hud.HudPreview
export const previewAnimation = hud.previewAnimation
