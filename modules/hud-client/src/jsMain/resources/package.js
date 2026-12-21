'use strict';

// This object belongs to the tab. Only a successful import replaces the last replayable inputs.
let packageRequest;
const importDialog = byId('importDialog');
const importForm = byId('importForm');
const importAlert = importDialog.querySelector('[role=alert]');
const localPackages = document.body.hasAttribute('data-packages') &&
    location.protocol === 'http:' && location.hostname === '127.0.0.1';

async function packageResponse(action, args) {
    const source = action === 'import' || action === 'edit' ? args : packageRequest;
    if (!localPackages || !source.consent) throw new Error('Use the downloaded Viewer and allow local preview.');
    const response = await fetch('/preview', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ...source, version: args.version ?? version.value, tick: action === 'import' ? 22 : args.tick ?? tick })
    });
    if (!response.ok) throw new Error('Cannot reach local simulation');
    return response.json();
}

function describeDiagnostic({ severity, code, location, message, correction }) {
    const source = [location.name, location.line, location.column].filter(Boolean).join(':');
    return [severity, code, source, location.path, message, correction].filter(Boolean).join(' · ');
}

function showPackage(request, result) {
    byId('diagnostics').replaceChildren(
        ...result.validation.diagnostics.map(item => element('li', describeDiagnostic(item)))
    );
    packageRequest = request;
    byId('welcome').classList.remove('local-only');
    for (const input of document.querySelectorAll('#playerSettings :is(input, select), #responses input')) input.disabled = false;
    for (const form of [byId('conditions'), byId('responses')]) {
        form.querySelector('.primary').classList.remove('local-only');
        form.querySelector('.cancel').textContent = 'Cancel';
        form.querySelector('.scenarioHint').hidden = false;
    }
    byId('sampleInfo').hidden = true;
    byId('packageInfo').hidden = false;
    byId('packageTitle').textContent = request.mode === 'fresh' ? 'Fresh installation' : 'Focused changes';
    byId('exportFiles').textContent = result.exportError ?? (result.download ?
        'ZIP contents · ' + result.exported.join(', ') : 'No files differ from the baseline yet.');
    byId('downloadZip').disabled = !result.download;
    byId('packageDefaults').textContent = 'Plugin defaults · ' + (result.defaults.join(', ') || 'None');
}

async function applyScenarioEdit(dialog, change) {
    dialog.inert = true;
    dialog.oncancel = event => event.preventDefault();
    dialog.querySelector('[role=alert]').textContent = 'Replaying changes…';
    try {
        const playerEdits = (packageRequest.playerEdits ?? []).filter(edit => edit.tick <= tick);
        playerEdits.push({ tick, ...change });
        await submit('edit', { ...packageRequest, playerEdits });
    } finally {
        dialog.inert = false;
        dialog.oncancel = null;
    }
}

byId('downloadZip').onclick = () => downloadZip(session.download, packageRequest.mode);

function downloadZip(encoded, name) {
    const bytes = Uint8Array.from(atob(encoded), c => c.charCodeAt(0));
    const link = document.createElement('a');
    link.href = URL.createObjectURL(new Blob([bytes], { type: 'application/zip' }));
    link.download = 'TitleManager-' + name + '.zip';
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 1000);
}

byId('editPackage').onclick = () => openPackageEditor(packageRequest, session.files, 'edit');

function openPackageEditor(request, sources, action) {
    const editor = byId('editor');
    const alert = editor.querySelector('[role=alert]');
    openEditor({ ...sources }, 'Drafts save your changes without validation or defaults. Cancel discards unsaved edits.');
    text.oninput = () => {
        const name = filename.value;
        // Textareas normalize newlines. Keep Windows files in their original format.
        files[name] = sources[name].includes('\r\n') ? text.value.replaceAll('\n', '\r\n') : text.value;
    };
    byId('save').textContent = 'Apply and replay';
    byId('save').onclick = () => apply(false);
    byId('downloadDraft').hidden = false;
    byId('downloadDraft').onclick = () => apply(true);
    async function apply(draftOnly) {
        editor.inert = true;
        editor.oncancel = event => event.preventDefault();
        alert.textContent = draftOnly ? 'Preparing draft…' : 'Replaying edits…';
        try {
            const edits = { ...request.edits };
            for (const [path, content] of Object.entries(files)) {
                if (content !== sources[path]) edits[path] = content;
            }
            if (draftOnly) {
                const result = await packageResponse(action, { ...request, edits, draftOnly });
                if (result.error) throw new Error(result.error);
                downloadZip(result.draft, 'draft-' + request.mode);
                alert.textContent = 'Draft saved without validation. Apply and replay before installing.';
            } else {
                await submit(action, { ...request, edits });
            }
        } catch (error) {
            alert.textContent = error.message;
        } finally {
            editor.inert = false;
            editor.oncancel = null;
        }
    }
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
