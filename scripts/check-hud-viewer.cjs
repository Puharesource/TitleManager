const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const { chromium } = require('playwright');

const [, , url, staging] = process.argv;

// Hand-authored 1.20.4 packets. The Viewer consumes them through the same Scenario
// entry point as the packaged sample, independently of the plugin's text encoder.
async function verifyStyledReplay(page) {
    const packet = (id, payload, tick = 0) => ({ tick, id, payload, recipient: 'Alice' });
    // NBT text "Hi" in hud:heading, bold gold, then an RGB non-bold "A" and inherited "!".
    const greeting = '0a0800047465787400024869080004666f6e74000b6875643a68656164696e67' +
        '010004626f6c6401080005636f6c6f720004676f6c6409000565787472610a00000002' +
        '08000474657874000141010004626f6c6400080005636f6c6f7200072331324142333400' +
        '080004746578740001210000';
    const secret = '0a0800047465787400044869646501000a6f62667573636174656401' +
        '0100066974616c69630101000a756e6465726c696e65640101000d737472696b657468726f75676801' +
        '080004666f6e7400116d696e6563726166743a756e69666f726d00';
    const subtitle = greeting.replace('6875643a68656164696e67', '6875643a63617074696f6e');
    const sample = {
        versions: ['1.20.4'], version: '1.20.4', adapters: [], tickDurations: {}, tick: 12, endTick: 120,
        environment: [{tick: 0, online: [{name: 'Alice'}, {name: 'Bob'}], disconnectedAt: {}, worlds: {}}],
        packets: [
            packet(0x63, greeting), packet(0x61, greeting), packet(0x4a, greeting),
            packet(0x6a, greeting + greeting),
            packet(0x5c, '036f626a00' + greeting + '0000'), packet(0x55, '01036f626a'),
            packet(0x5f, '0161036f626a0201' + greeting + '0102' + greeting)
        ],
        upcoming: [packet(0x4a, secret, 13), packet(0x4a, '0800044e657874', 15),
            packet(0x61, subtitle, 16)]
    };
    await page.route('**/scenario.js', route => route.fulfill({
        contentType: 'application/javascript', body: 'const sampleReplays = ' + JSON.stringify({'1.20.4': sample})
    }));
    await page.goto(url);
    await page.click('#toggleList');
    for (const selector of ['#title', '#subtitle', '#actionbar', '#playerList > div:first-child',
        '#playerList > div:last-child', '#sidebar > div:first-child', '#sidebar > div:last-child > span:first-child',
        '#sidebar .score']) {
        const styles = await page.locator(selector + ' > span').evaluateAll(nodes =>
            nodes.map(span => [span.textContent, getComputedStyle(span).color, getComputedStyle(span).fontWeight]));
        assert.deepEqual(styles, [
            ['Hi', 'rgb(255, 170, 0)', '700'], ['A', 'rgb(18, 171, 52)', '400'], ['!', 'rgb(255, 170, 0)', '700']
        ], selector);
    }
    const warning = page.locator('#fontWarning');
    assert.ok(await warning.isVisible(), 'A preview warning appears below the HUD');
    const message = await warning.textContent();
    assert.equal(message.match(/hud:heading/g)?.length, 1);
    assert.match(message, /width/i);
    assert.match(message, /glyph/i);
    assert.match(message, /fallback/i);
    await page.selectOption('#recipient', 'Bob');
    assert.equal(await warning.isVisible(), false);
    await page.selectOption('#recipient', 'Alice');
    await page.click('#tick');
    const first = await page.textContent('#actionbar');
    assert.equal(first.length, 4);
    assert.notEqual(first, 'Hide');
    const style = await page.locator('#actionbar span').evaluate(node => {
        const { fontStyle, textDecorationLine } = getComputedStyle(node);
        return [fontStyle, textDecorationLine];
    });
    assert.deepEqual(style, ['italic', 'underline line-through']);
    assert.match(await warning.textContent(), /minecraft:uniform/);
    await page.click('#tick');
    assert.notEqual(await page.textContent('#actionbar'), first);
    await page.click('#tick');
    assert.equal(await page.textContent('#actionbar'), 'Next');
    assert.doesNotMatch(await warning.textContent(), /minecraft:uniform/);
    await page.click('#tick');
    assert.match(await warning.textContent(), /hud:caption/);
    await page.press('#seek', 'End');
    assert.doesNotMatch(await warning.textContent(), /hud:caption/);
    assert.equal(await page.textContent('#actionbar'), '');
    assert.equal(await page.textContent('#title'), '');
}

async function verify(page) {
    page.setDefaultTimeout(60000);
    await page.goto(url);
    const ready = () => page.waitForSelector('main:not([inert]) #version');
    async function importDesign(name, seconds) {
        await page.click('#importZip');
        await page.setInputFiles('#archive', staging + '/' + name + '.zip');
        await page.fill('#seconds', String(seconds));
        await page.check('#consent');
        await page.click('#importForm .primary');
        await page.waitForSelector('#importForm:not([inert])', { state: 'attached' });
        assert.equal(await page.isVisible('#importDialog'), false, await page.textContent('#importForm [role=alert]'));
    }

    await ready();
    assert.ok(await page.isVisible('#sampleInfo'));
    await importDesign('classic', 30);
    await page.press('#seek', 'End');
    assert.match(await page.textContent('#position'), /^Tick 600 /);
    await importDesign('ravnborg', 10);
    assert.match(await page.textContent('#position'), /^Tick 22 /);
    assert.match(await page.textContent('#sidebar'), /Ravnborg/);
    await page.click('#environment');
    assert.ok(await page.isEnabled('#ping'));
    await page.fill('#world', 'Keep');
    await page.fill('#worldTime', '18000');
    await page.fill('#ping', '42');
    await page.fill('#permissions', 'hud.vip');
    await page.click('#conditions .primary');
    await ready();
    assert.equal(await page.isVisible('#environmentDialog'), false, await page.textContent('#status'));
    await page.selectOption('#version', '1.8.8');
    await ready();
    assert.equal(await page.inputValue('#version'), '1.8.8', await page.textContent('#status'));
    await page.click('#environment');
    assert.equal(await page.inputValue('#world'), 'Keep');
    assert.equal(await page.inputValue('#worldTime'), '18000');
    assert.equal(await page.inputValue('#ping'), '42');
    assert.equal(await page.inputValue('#permissions'), 'hud.vip');
    await page.click('#conditions .cancel');
    await page.press('#seek', 'End');
    assert.match(await page.textContent('#sidebar'), /Ravnborg/);
    await page.press('#seek', 'Home');
    await page.click('#environment');
    assert.equal(await page.inputValue('#world'), 'world');
    await page.click('#conditions .cancel');
    const download = page.waitForEvent('download');
    await page.click('#downloadZip');
    const zip = await (await download).path();
    assert.match(execFileSync('unzip', ['-p', zip, 'scoreboard.yml'], {encoding: 'utf8'}), /Ravnborg/);
}

(async () => {
    const browser = await chromium.launch();
    try {
        await verifyStyledReplay(await browser.newPage());
        if (staging) await verify(await browser.newPage());
    } finally {
        await browser.close();
    }
})();
