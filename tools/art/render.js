// node tools/art/render.js <out-dir>  – renders all scene artworks as WebP
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
const scenes = { rain: 11, storm: 7, window: 5, tent: 3, fire: 19, bolt: 23, home: 4, moon: 8, umbrella: 15, cloud: 21, sea: 31, night: 9, breath: 12 };
(async () => {
  const out = process.argv[2]; fs.mkdirSync(out, { recursive: true });
  const b = await chromium.launch(); const p = await b.newPage();
  await p.goto('file://' + path.join(__dirname, 'render.html'));
  for (const [name, seed] of Object.entries(scenes)) {
    const url = await p.evaluate(([n, s]) => window.renderScene(n, s), [name, seed]);
    fs.writeFileSync(path.join(out, `art_${name}.webp`), Buffer.from(url.split(',')[1], 'base64'));
    console.log(name);
  }
  await b.close();
})();
