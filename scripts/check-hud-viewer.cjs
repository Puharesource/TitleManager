const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const { chromium } = require('playwright');

const [, , url, staging] = process.argv;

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
    await page.selectOption('#version', '1.8.8');
    await ready();
    assert.equal(await page.inputValue('#version'), '1.8.8', await page.textContent('#status'));
    assert.match(await page.textContent('#sidebar'), /Ravnborg/);
    const download = page.waitForEvent('download');
    await page.click('#downloadZip');
    const zip = await (await download).path();
    assert.match(execFileSync('unzip', ['-p', zip, 'scoreboard.yml'], {encoding: 'utf8'}), /Ravnborg/);
}

(async () => {
    const browser = await chromium.launch();
    try {
        await verify(await browser.newPage());
    } finally {
        await browser.close();
    }
})();
