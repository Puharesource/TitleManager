'use strict';

const listToggle = document.getElementById('toggleList');
listToggle.onclick = () => {
    listToggle.setAttribute('aria-pressed', listToggle.getAttribute('aria-pressed') !== 'true');
    showPlayerList();
    showPreviewWarnings();
    scrambleText();
};

function showPlayerList() {
    const overlay = byId('playerList');
    listToggle.disabled = !recipient.value;
    const list = client.playerList(!listToggle.disabled && listToggle.getAttribute('aria-pressed') === 'true');
    drawList(overlay, list, formattedText);
}
