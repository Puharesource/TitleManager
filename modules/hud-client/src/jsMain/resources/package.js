'use strict';

// This object belongs to the tab. Only a successful import replaces the last replayable inputs.
let packageRequest;
const importDialog = byId('importDialog');
const importForm = byId('importForm');
const importAlert = importDialog.querySelector('[role=alert]');
const localPackages = document.body.hasAttribute('data-packages') &&
    location.protocol === 'http:' && location.hostname === '127.0.0.1';

async function packageResponse(action, args) {
    const source = action === 'import' ? args : packageRequest;
    if (!localPackages || !source.consent) throw new Error('Use the downloaded Viewer and allow local preview.');
    const response = await fetch('/preview', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ...source, version: args.version ?? version.value, tick: action === 'import' ? 22 : args.tick ?? tick })
    });
    if (!response.ok) throw new Error('Cannot reach local simulation');
    return response.json();
}

function showPackage(request, result) {
    packageRequest = request;
    byId('sampleInfo').hidden = true;
    byId('packageInfo').hidden = false;
    byId('packageDefaults').textContent = 'Plugin defaults · ' + (result.defaults.join(', ') || 'None');
}

async function readArchive(file) {
    if (file.size > 256 * 1024) throw new Error('Choose a ZIP up to 256 KiB.');
    const bytes = new Uint8Array(await file.arrayBuffer());
    let binary = '';
    for (let offset = 0; offset < bytes.length; offset += 8192) {
        binary += String.fromCharCode(...bytes.subarray(offset, offset + 8192));
    }
    return btoa(binary);
}

byId('packageMode').onchange = () => {
    byId('baselineLabel').hidden = byId('baseline').disabled = byId('packageMode').value !== 'focused';
};
byId('importZip').hidden = !localPackages;
byId('importZip').onclick = () => {
    pause();
    importForm.reset();
    byId('packageMode').onchange();
    importAlert.textContent = '';
    importDialog.showModal();
};
importForm.onsubmit = async event => {
    event.preventDefault();
    if (!localPackages || !byId('consent').checked) return;
    importForm.inert = true;
    importDialog.oncancel = event => event.preventDefault();
    importAlert.textContent = 'Running the local simulation…';
    try {
        const mode = byId('packageMode').value;
        await submit('import', {
            consent: true, mode,
            archive: await readArchive(byId('archive').files[0]),
            baseline: mode === 'focused' ? await readArchive(byId('baseline').files[0]) : undefined,
            firstWorld: byId('firstWorld').value.trim(), returningWorld: byId('returningWorld').value.trim(),
            seconds: byId('seconds').valueAsNumber
        });
    } catch (error) {
        importAlert.textContent = error.message;
    } finally {
        importForm.inert = false;
        importDialog.oncancel = null;
    }
};
