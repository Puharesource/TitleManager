'use strict';

// Original 8×8 previews. A packet identifier is only a lookup key, never a URL.
const spritePreviews = new Map([
    ['minecraft:item/diamond', [
        ['..1111..', '.144321.', '14333221', '14443221', '.143221.', '..1321..', '...11...', '........'],
        ['#055665', '#129fba', '#40ede7', '#d2ffff']
    ]],
    ['minecraft:item/emerald', [
        ['..1111..', '.143321.', '14333221', '14323221', '14323221', '14333221', '.122221.', '..1111..'],
        ['#075241', '#09a755', '#56f294', '#cbffd2']
    ]],
    ['minecraft:item/experience_bottle', [
        ['..1111..', '...21...', '..1441..', '.143221.', '14233321', '12343221', '.123321.', '..1111..'],
        ['#684fa4', '#348c7e', '#92ed41', '#efffc4']
    ]],
    ['minecraft:block/stone', [
        ['22333122', '11222223', '33211222', '22223312', '21332212', '22222122', '32231223', '22122232'],
        ['#777', '#939393', '#aeaeae']
    ]]
]);
const unknownAsset = [
    ['11112222', '11112222', '11112222', '11112222', '22221111', '22221111', '22221111', '22221111'],
    ['#331836', '#f34adb']
];

function headPreview(player, hat) {
    if (player.includes(':') && player !== 'minecraft:entity/player/wide/steve') return null;
    let seed = 0;
    for (const char of player) seed = (31 * seed + char.charCodeAt(0)) | 0;
    const accent = 'hsl(' + (seed >>> 0) % 360 + ' 64% 48%)';
    return [
        [hat ? '55555555' : '11111111', hat ? '55544555' : '11111111',
            '11222211', '12222221', '24522542', '22333322', '12233221', '11111111'],
        ['#442919', '#ddaa83', '#aa6550', '#fff', accent]
    ];
}

function previewObject({image: {sprite, atlas, player, hat}, shadow, bold}) {
    const itemAtlas = version.value === '1.21.9' ? 'minecraft:blocks' : 'minecraft:items';
    const expected = sprite?.startsWith('minecraft:item/') ? itemAtlas : 'minecraft:blocks';
    const preview = player ? headPreview(player, hat) : atlas === expected && spritePreviews.get(sprite);
    const description = player ? player + ', outer layer ' + (hat ? 'on' : 'off') : sprite + ' in ' + atlas;
    const icon = document.createElement('canvas');
    icon.width = icon.height = 8;
    // Both glyph providers advance 8 GUI pixels, plus 1 for bold.
    if (bold) icon.style.marginRight = '.125em';
    icon.setAttribute('role', 'img');
    icon.title = (preview ? 'Preview of ' : 'Stand-in for ') + description;
    icon.setAttribute('aria-label', icon.title);
    if (!preview) icon.dataset.standIn = sprite ?? player;
    if (shadow !== 0) icon.style.filter = 'drop-shadow(' +
        (shadow == null ? 'var(--shadow-offset) #0009' : textShadow(shadow)) + ')';

    const [rows, colors] = preview || unknownAsset;
    const context = icon.getContext('2d');
    for (const [y, row] of rows.entries()) {
        for (let x = 0; x < row.length; x++) {
            if (row[x] === '.') continue;
            context.fillStyle = colors[Number(row[x]) - 1];
            context.fillRect(x, y, 1, 1);
        }
    }
    return icon;
}

function showObjectWarning() {
    const images = byId('viewport').querySelectorAll('canvas');
    const warning = byId('objectWarning');
    warning.hidden = images.length === 0;
    const unknown = new Set([...images].map(icon => icon.dataset.standIn).filter(Boolean));
    const message = images.length ? 'Offline preview uses sample artwork. No skins or resource packs are downloaded.' +
        (unknown.size ? ' Checkerboard stand-ins for ' + [...unknown].join(', ') + '.' : '') : '';
    if (warning.textContent !== message) warning.textContent = message;
}
