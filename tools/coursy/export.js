/*
 * Reporte le livre de « Coursy de poche » dans Cairn.
 * Usage : node tools/coursy/export.js <dossier avec aliments.js, recettes.js et moteur.js>
 * Écrit aliments.txt et recettes.txt dans app/src/main/resources/coursy. Les plats de la famille (ETAPES) ne sont pas exportés.
 */
const fs = require('fs'), path = require('path'), vm = require('vm');
const source = process.argv[2], target = path.join(__dirname, '../../app/src/main/resources/coursy');
const code = ['aliments', 'recettes', 'moteur'].map(f => fs.readFileSync(path.join(source, f + '.js'), 'utf8')).join('\n');
const { foods, recipes, vegetables, hidden } = vm.runInNewContext(
  code + ';({ foods: ALIMENTS, recipes: TOUTES, vegetables: Object.keys(LEG).concat("betterave", "navet"), hidden: CACHE })', {}, { timeout: 20000 });

// Le nom de l'aliment dans Cairn, quand il diffère : le placard et les tickets s'en servent déjà.
const NAMES = {
  poulet: 'Poulet', dinde: 'Dinde', porc: 'Porc', blanc: 'Blanc de dinde', saumon: 'Saumon', colin: 'Colin', thon: 'Thon', sardine: 'Sardines',
  creme: 'Crème', fromage: 'Fromage', chevre: 'Chèvre', frais: 'Fromage frais', rahka: 'Fromage blanc', brisee: 'Pâte brisée', concombre: 'Concombre',
  salade: 'Salade', chou: 'Chou', butternut: 'Courge', navet: 'Rutabaga', baies: 'Fruits rouges', semoule: 'Couscous', poischiche: 'Pois chiches',
  rouge: 'Haricots rouges', saucepizza: 'Sauce à pizza', pesto: 'Pesto', tortilla: 'Tortillas', pain: 'Pain', chocolat: 'Chocolat', levure: 'Levure',
  nouilles: 'Nouilles', bouillon: 'Bouillon', curry: 'Curry', paprika: 'Paprika',
};
const UNITS = { 'pièce': 'PIECE', g: 'GRAM', ml: 'MILLILITER', paquet: 'PACK', pot: 'JAR', bouteille: 'BOTTLE', 'boîte': 'CAN', tranche: 'SLICE' };
const PLANT_PROTEINS = ['tofu', 'poischiche', 'lentille', 'corail', 'rouge', 'oeuf', 'feta', 'chevre', 'halloumi'];
const straight = s => s.replace(/’/g, "'");
const checked = s => { if (/[|\n]/.test(s)) throw new Error('séparateur dans : ' + s); return s; };

fs.mkdirSync(target, { recursive: true });
fs.writeFileSync(path.join(target, 'aliments.txt'), Object.values(foods).map(f => [
  f.id, straight(NAMES[f.id] || f.nom), UNITS[f.unite], f.gr.join(' '), (f.peut || []).join(' '), f.cout, f.saison ? f.saison.join('-') : '',
  (f.frais ? 'f' : '') + (f.base ? 'b' : '') + (vegetables.includes(f.id) ? 'v' : '') + (PLANT_PROTEINS.includes(f.id) ? 'p' : ''), hidden[f.id] || '',
].map(x => checked(String(x))).join('|')).join('\n') + '\n');

// Même règle que foodKey dans Cairn : deux plats de même clé n'en font qu'un.
const key = s => s.toLowerCase().replace(/œ/g, 'oe').normalize('NFD').replace(/\p{M}+/gu, '').split(/[^a-z0-9]+/)
  .filter(w => w && !/^(de|du|des|d|la|le|les|l|a|au|aux)$/.test(w)).map(w => w.length > 3 ? w.replace(/[sx]$/, '') : w).join('-');
const names = new Set();
fs.writeFileSync(path.join(target, 'recettes.txt'), recipes.filter(r => !names.has(key(r.nom)) && names.add(key(r.nom))).map(r => [
  straight(r.nom), r.mo, Math.round(r.min), r.auto ? 'c' : '', r.lien,
  Object.entries(r.ing).map(([id, q]) => id + (q ? ' ' + Math.round(q * 100) / 100 : '')).join(','), r.et.map(straight).join('/'),
].map(x => checked(String(x))).join('|')).join('\n') + '\n');
