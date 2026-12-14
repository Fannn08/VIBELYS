// Halaman panel admin. Isinya statis; semua data diambil dari /admin/api/* memakai token admin.
export const ADMIN_HTML = String.raw`<!doctype html>
<html lang="id">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<meta name="theme-color" content="#0f1220">
<title>VIBELYS Admin</title>
<style>
:root{--bg:#0f1220;--card:#181c2e;--card2:#1e2338;--line:#2a3050;--text:#f1f2fa;--mute:#9aa0bd;--acc:#8b7bff;--accbg:#3b3170;--ok:#5ee0b0;--warn:#ffcc66;--bad:#ff5468;--blue:#4da3ff}
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
html,body{margin:0;background:var(--bg);color:var(--text);font:15px/1.45 system-ui,-apple-system,Segoe UI,Roboto,sans-serif}
body{padding:0 16px 96px;max-width:760px;margin:auto}
.hidden{display:none!important}
.top{display:flex;align-items:center;gap:12px;padding:18px 0 6px}
.logo{width:46px;height:46px;border-radius:50%;background:var(--accbg);display:grid;place-items:center;font-weight:700;font-size:20px;flex:none}
.top .t{flex:1}.top b{font-size:17px;display:block}.top span{color:var(--mute);font-size:13px}
.link{background:none;border:0;color:var(--bad);font:inherit;font-weight:600;padding:8px;cursor:pointer;width:auto;margin:0}
.eyebrow{color:#b9aeff;font-size:12px;letter-spacing:2px;text-transform:uppercase;font-weight:700;margin:22px 0 2px}
h1{font-size:30px;margin:0 0 14px;letter-spacing:-.5px}
h2{font-size:12px;color:var(--mute);text-transform:uppercase;letter-spacing:1px;margin:24px 4px 8px}
.card{background:var(--card);border:1px solid var(--line);border-radius:22px;padding:16px 18px}
.hero{background:linear-gradient(135deg,#2d2a55,#1c2140);border-color:#4a4294;display:flex;align-items:center;justify-content:space-between}
.hero .lbl{color:#c9c2ff;font-size:14px}.hero .num{font-size:44px;font-weight:700;letter-spacing:-1px;line-height:1.1}
.ico{width:64px;height:64px;border-radius:18px;background:#3b3170;border:1px solid #5a4fb0;display:grid;place-items:center}
.ico svg{width:30px;height:30px}
.grid{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin-top:12px}
.stat{min-height:120px;display:flex;flex-direction:column;justify-content:space-between}
.stat .num{font-size:36px;font-weight:700;line-height:1}.stat .lbl{font-size:15px;color:var(--mute)}
.stat .row0{display:flex;justify-content:space-between;align-items:flex-start}
.c1{color:#6ee7c0}.c2{color:#ffd080}.c3{color:#8fd3ff}.c4{color:#c6b8ff}.c5{color:var(--bad)}
.pill{background:#1d3a35;color:var(--ok);border-radius:999px;padding:6px 14px;font-size:13px;font-weight:600}
.pill.bad{background:#3d1f2a;color:var(--bad)}
.line{display:flex;align-items:center;justify-content:space-between;gap:10px}
input,textarea,select{font:inherit;color:var(--text);background:transparent;border:1.5px solid #4a5078;border-radius:14px;padding:14px 16px;width:100%;outline:none}
input:focus,textarea:focus{border-color:var(--acc)}
textarea{resize:none;min-height:110px}
button{font:inherit;cursor:pointer}
.btn{background:var(--acc);color:#12102a;border:0;border-radius:999px;padding:15px;font-weight:700;width:100%;margin-top:12px}
.btn[disabled]{background:#2b3050;color:#6d7391}
.btn.ghost{background:transparent;color:var(--text);border:1.5px solid var(--line)}
.btn.danger{background:var(--bad);color:#fff}
.chips{display:flex;flex-wrap:wrap;gap:8px}
.chip{border:1.5px solid var(--line);background:transparent;color:var(--text);border-radius:999px;padding:9px 16px;font-size:14px;width:auto}
.chip.on{border-color:var(--acc);background:#2a2552;color:#fff}
.chip.on::before{content:"\2713 "}
.hint{color:var(--mute);font-size:13px;margin:4px 2px 10px;white-space:pre-wrap}
.err{color:var(--bad);min-height:20px;font-size:14px;margin-top:8px}
.user{display:flex;align-items:center;gap:12px;padding:13px 4px;border-bottom:1px solid var(--line);cursor:pointer}
.user:last-child{border:0}
.av{width:42px;height:42px;border-radius:50%;background:var(--card2);display:grid;place-items:center;font-weight:700;color:#c6b8ff;flex:none}
.user .m{flex:1;min-width:0}.user .n{font-weight:700;display:flex;align-items:center;gap:6px}
.user .s{color:var(--mute);font-size:12.5px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.tag{font-size:11px;border-radius:999px;padding:2px 8px;background:#2a2f4d;color:#c9cdea;font-weight:600}
.tag.bad{background:#3d1f2a;color:var(--bad)}.tag.on{background:#1d3a35;color:var(--ok)}
.vf{width:18px;height:18px;flex:none}
.sheetbg{position:fixed;inset:0;background:rgba(5,6,14,.65);z-index:20;display:flex;align-items:flex-end;justify-content:center}
.sheet{background:var(--card);border:1px solid var(--line);border-radius:26px 26px 0 0;width:100%;max-width:760px;max-height:92vh;overflow:auto;padding:20px 18px 28px}
.sheet h3{margin:0 0 4px;font-size:22px}
.sw{display:flex;align-items:center;justify-content:space-between;padding:12px 0;border-bottom:1px solid var(--line)}
.sw input{display:none}.sw .k{width:46px;height:28px;background:#2b3050;border-radius:999px;position:relative;flex:none;transition:.15s}
.sw .k::after{content:"";position:absolute;top:3px;left:3px;width:22px;height:22px;border-radius:50%;background:#aab;transition:.15s}
.sw input:checked+.k{background:var(--acc)}.sw input:checked+.k::after{left:21px;background:#fff}
.two{display:grid;grid-template-columns:1fr 1fr;gap:10px}
label.f{display:block;color:var(--mute);font-size:12px;text-transform:uppercase;letter-spacing:.8px;margin:14px 2px 6px}
nav{position:fixed;left:0;right:0;bottom:0;background:#12162a;border-top:1px solid var(--line);display:flex;justify-content:center;z-index:10;padding:8px 6px calc(8px + env(safe-area-inset-bottom))}
nav .in{display:flex;width:100%;max-width:760px}
nav button{flex:1;background:none;border:0;color:var(--mute);font-size:12px;font-weight:600;display:flex;flex-direction:column;align-items:center;gap:4px;padding:6px 0;border-radius:18px}
nav button svg{width:24px;height:24px}
nav button.on{color:#d6ceff;background:var(--accbg)}
.toast{position:fixed;left:50%;transform:translateX(-50%);bottom:90px;background:#2b3050;color:#fff;padding:11px 20px;border-radius:999px;z-index:40;font-size:14px;max-width:90%}
.row{display:flex;align-items:center;gap:10px;padding:7px 0;border-bottom:1px solid var(--line)}
.row:last-child{border:0}.row .k{flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.row .n{color:var(--mute)}
.bar{height:6px;background:var(--acc);border-radius:3px}.barbg{width:90px;height:6px;background:var(--line);border-radius:3px;flex:none}
svg.ch{width:100%;height:120px;display:block}
pre{white-space:pre-wrap;word-break:break-all;font-size:11px;color:var(--mute);margin:8px 0 0;max-height:220px;overflow:auto}
details{border-bottom:1px solid var(--line);padding:8px 0}details:last-child{border:0}summary{cursor:pointer}
.sub{color:var(--mute);font-size:13px}
.note{border-bottom:1px solid var(--line);padding:12px 0}.note:last-child{border:0}.note b{display:block}
/* efek nama */
.fx-gradient{background:linear-gradient(90deg,#8b7bff,#ff6ad5);-webkit-background-clip:text;background-clip:text;color:transparent}
.fx-glow{color:#fff;text-shadow:0 0 8px rgba(255,255,255,.9),0 0 18px rgba(170,190,255,.7)}
.fx-shimmer{background:linear-gradient(110deg,#8a8fa3 20%,#fff 40%,#8a8fa3 60%);background-size:220% 100%;-webkit-background-clip:text;background-clip:text;color:transparent;animation:shim 2.4s linear infinite}
.fx-rainbow{background:linear-gradient(90deg,#3df05b,#e8f03d,#ff9a3d,#ff3d3d);-webkit-background-clip:text;background-clip:text;color:transparent}
.fx-fire{background:linear-gradient(90deg,#ff8a3d,#ffd06b);-webkit-background-clip:text;background-clip:text;color:transparent}
.fx-neon{color:#7dfbe0;text-shadow:0 0 6px #19e6c1,0 0 16px #19e6c1}
@keyframes shim{to{background-position:-220% 0}}
.fx-glitch{color:#fff;text-shadow:2px 0 #ff2d55,-2px 0 #00e5ff;animation:gl 1.2s steps(2) infinite}
.fx-blood{background:linear-gradient(90deg,#ff1744,#8b0000);-webkit-background-clip:text;background-clip:text;color:transparent;filter:drop-shadow(0 3px 2px #5a0000)}
.fx-ghost{color:#eaf2ff;text-shadow:0 0 12px #b9d4ff;animation:gh 2.4s ease-in-out infinite}
.fx-toxic{background:linear-gradient(90deg,#b2ff59,#00e676);-webkit-background-clip:text;background-clip:text;color:transparent;filter:drop-shadow(0 0 6px #76ff03)}
.fx-ice{background:linear-gradient(90deg,#fff,#4fc3f7);-webkit-background-clip:text;background-clip:text;color:transparent;filter:drop-shadow(0 0 5px #00b8ff)}
.fx-gold{background:linear-gradient(90deg,#b8860b,#fff1a8,#ffc107);-webkit-background-clip:text;background-clip:text;color:transparent}
.fx-jelly{display:inline-block;background:linear-gradient(90deg,#ff7eb6,#ffd36e,#7ee8ff);-webkit-background-clip:text;background-clip:text;color:transparent;animation:jl 1s ease-in-out infinite}
.fx-candy{background:linear-gradient(90deg,#ff8fd8,#fff176,#80f0ff);-webkit-background-clip:text;background-clip:text;color:transparent}
.fx-alien{background:linear-gradient(90deg,#39ff14,#b400ff);-webkit-background-clip:text;background-clip:text;color:transparent;filter:drop-shadow(0 0 6px #39ff14)}
.fx-pumpkin{background:linear-gradient(90deg,#ffa000,#ff5e00);-webkit-background-clip:text;background-clip:text;color:transparent;filter:drop-shadow(0 0 6px #9c27b0)}
.fx-aurora{background:linear-gradient(90deg,#5cffb8,#4fc3f7,#b388ff);background-size:200% 100%;-webkit-background-clip:text;background-clip:text;color:transparent;filter:drop-shadow(0 0 6px #3ddcff);animation:shim 3s linear infinite}
.fx-sakuraname{background:linear-gradient(90deg,#ffd6e8,#ff9cc8,#fff);-webkit-background-clip:text;background-clip:text;color:transparent;filter:drop-shadow(0 0 6px #ff6faf)}
.fx-galaxy{background:linear-gradient(90deg,#5b3df5,#b45cff,#ff7ad9,#3fa9ff);background-size:200% 100%;-webkit-background-clip:text;background-clip:text;color:transparent;filter:drop-shadow(0 0 7px #7c4dff);animation:shim 3.4s linear infinite}
.fx-sunset{background:linear-gradient(90deg,#ffb36b,#ff7a9e,#b57cff);-webkit-background-clip:text;background-clip:text;color:transparent}
.fx-hologram{background:linear-gradient(110deg,#7cf7ff,#ff9ae8,#fff,#b9a6ff);background-size:220% 100%;-webkit-background-clip:text;background-clip:text;color:transparent;animation:shim 2s linear infinite}
.fx-bubbletea{display:inline-block;background:linear-gradient(90deg,#b07a55,#ffe9cf,#d9a57b);-webkit-background-clip:text;background-clip:text;color:transparent;animation:bt 1.1s ease-in-out infinite}
.fx-kitty{display:inline-block;background:linear-gradient(90deg,#ff8fc0,#fff,#ffc2dd);-webkit-background-clip:text;background-clip:text;color:transparent;animation:kt .5s ease-in-out infinite alternate}
.fx-wobble{display:inline-block;background:linear-gradient(90deg,#ffb3c7,#ffe29a,#b5f0c0,#a8d8ff);-webkit-background-clip:text;background-clip:text;color:transparent;animation:wb .7s ease-in-out infinite alternate}
.fx-popcorn{display:inline-block;background:linear-gradient(90deg,#ffe066,#fff,#ffc83d);-webkit-background-clip:text;background-clip:text;color:transparent;animation:pc 1s ease-out infinite}
.fx-pixel{color:#7cff8b;text-shadow:3px 3px 0 #1b1b3a;animation:px .8s steps(1) infinite}
@keyframes bt{50%{transform:translateY(-3px)}}
@keyframes kt{from{transform:rotate(-4deg)}to{transform:rotate(4deg)}}
@keyframes wb{from{transform:rotate(-6deg) translateX(-2px)}to{transform:rotate(6deg) translateX(2px)}}
@keyframes pc{0%,70%,100%{transform:translateY(0)}30%{transform:translateY(-6px)}}
@keyframes px{50%{color:#ff7ce0}}
@keyframes gl{50%{text-shadow:-3px 0 #ff2d55,3px 0 #00e5ff}}
@keyframes gh{50%{opacity:.5;transform:translateY(-2px)}}
@keyframes jl{50%{transform:scale(1.08,.9)}}
.live{display:inline-flex;align-items:center;gap:6px;font-size:11px;font-weight:700;letter-spacing:1px;color:var(--ok);margin-left:8px}
.live i{width:8px;height:8px;border-radius:50%;background:var(--ok);animation:lv 1.2s infinite}
@keyframes lv{50%{opacity:.25}}
.user.fresh{animation:fr 2.4s ease-out}
@keyframes fr{0%{background:rgba(94,224,176,.35)}100%{background:transparent}}
</style>
</head>
<body>
<div id="login" class="hidden" style="padding-top:60px">
  <div class="logo" style="margin-bottom:16px">V</div>
  <h1>VIBELYS Admin</h1>
  <div class="hint">Masuk dengan username VIBELYS kamu</div>
  <input id="usr" type="text" placeholder="Username" autocomplete="username" autocapitalize="none" autocorrect="off" spellcheck="false">
  <input id="pin" class="hidden" type="password" inputmode="numeric" placeholder="PIN admin" autocomplete="one-time-code" style="margin-top:10px">
  <input id="key" class="hidden" type="password" placeholder="Kunci admin (darurat, khusus owner)" autocomplete="off" style="margin-top:10px">
  <button class="btn" id="go">Masuk</button>
  <button class="link" id="usekey" style="color:var(--mute);font-weight:500;margin-top:6px">Pakai kunci admin</button>
  <div class="err" id="err"></div>
</div>
<div id="app" class="hidden">
  <div class="top"><div class="logo">V</div><div class="t"><b>VIBELYS Admin</b><span id="who">Panel pengelolaan</span></div><button class="link" id="out">Keluar</button></div>
  <main id="main"></main>
  <nav><div class="in" id="nav"></div></nav>
</div>
<div id="layer"></div>
<script>
(function(){
  var KEY="zann_admin_token";
  var EFFECTS=[["gradient","Gradasi"],["glow","Bercahaya"],["shimmer","Berkilau"],["rainbow","Pelangi"],["fire","Api"],["neon","Neon"],["glitch","Glitch 👾"],["blood","Darah 🩸"],["ghost","Hantu 👻"],["toxic","Racun ☣️"],["ice","Es ❄️"],["gold","Emas 👑"],["jelly","Agar-agar 🍮"],["candy","Permen 🍭"],["alien","Alien 👽"],["pumpkin","Labu 🎃"],["aurora","Aurora Malam ✨"],["sakuraname","Sakura Lembut 🌸"],["galaxy","Galaksi Ungu 🌌"],["sunset","Senja Pastel 🌇"],["hologram","Hologram Pelangi 💿"],["bubbletea","Boba Gemas 🧋"],["kitty","Kucing Goyang 🐱"],["wobble","Oleng Pastel 🥴"],["popcorn","Popcorn Loncat 🍿"],["pixel","Pixel 8-bit 👾"],["pfx_liquidglass","Animasi: Liquid Glass Neon Aura 🫧"],["pfx_glitchspark","Animasi: Dark Cyberpunk Glitch & Sparks ⚡"],["pfx_velvetsmoke","Animasi: Velvet Midnight Smoke 🌫️"],["pfx_golddust","Animasi: Golden Monochrome Dust ✨"],["pfx_circuit","Animasi: Cybernetic Circuit Pulse 🔌"],["pfx_crimsonflame","Animasi: Royal Crimson Flame 🔥"],["pfx_frostshards","Animasi: Mystic Frost Shards ❄️"],["pfx_voidshadow","Animasi: Void Shadow Aura 🕳️"],["pfx_neonpulse","Animasi: Neon Cyber Pulse 💠"],["pfx_starfield","Animasi: Celestial Starfield ⭐"],["pfx_indigostorm","Animasi: Electric Indigo Storm ⛈️"],["pfx_raindrop","Animasi: Monochrome Raindrop 💧"],["pfx_warp","Animasi: Hyper-Space Warp 🚀"],["pfx_solarflare","Animasi: Solar Flare Aura ☀️"],["pfx_signature","Animasi: Ultimate Zann Signature Aura 👑"],["pfx_bloodrain","Animasi: Hujan Darah 🩸"],["pfx_batswarm","Animasi: Kawanan Kelelawar 🦇"],["pfx_ghostfog","Animasi: Kabut Hantu Seram 👻"],["pfx_hellfire","Animasi: Api Neraka 🔥"],["pfx_demoneyes","Animasi: Mata Iblis 👁️"],["pfx_souls","Animasi: Arwah Biru 💙"],["pfx_pinkhearts","Animasi: Hati Pink Manis 💗"],["pfx_sakurapink","Animasi: Kelopak Sakura Pink 🌸"],["pfx_candybubble","Animasi: Gelembung Permen Pink 🫧"],["pfx_pinksparkle","Animasi: Bintang Pink Glitter 🎀"],["pfx_catpaws","Animasi: Jejak Kucing Pink 🐾"],["pfx_aurorawave","Animasi: Aurora Gelombang 🌌"],["pfx_firefly","Animasi: Kunang-kunang Malam ✨"],["pfx_snowfall","Animasi: Salju Lembut ❄️"],["pfx_matrixrain","Animasi: Hujan Kode Hijau 💻"],["pfx_confetti","Animasi: Konfeti Pesta 🎉"],["pfx_bobapop","Animasi: Boba Meletup 🧋"],["pfx_lavalamp","Animasi: Lava Lamp Senja 🫠"],["pfx_musicnotes","Animasi: Not Musik Melayang 🎵"],["pfx_meteor","Animasi: Hujan Meteor ☄️"],["pfx_toxicgas","Animasi: Gas Beracun ☣️"],["pfx_rosepetals","Animasi: Kelopak Mawar Merah 🌹"],["pfx_stardrop","Animasi: Bintang Jatuh ⭐"],["pfx_synthwave","Animasi: Synthwave Neon 🌆"],["pfx_jellyfish","Animasi: Ubur-ubur Neon 🪼"],["pfx_emeraldfire","Animasi: Api Zamrud 💚"],["frm_rosegold","Bingkai: Rose Gold"],["frm_sakurabloom","Bingkai: Sakura Bloom 🌸"],["frm_stormring","Profil: Cincin Petir Menggelegar ⚡"],["frm_cutebubble","Profil: Gelembung Imut 3D 🫧"],["frm_gothicbat","Profil: Kelelawar Gotik Aesthetic 🦇"],["frm_ghostwisp","Profil: Asap Hantu Seram 👻"],["frm_neonhalo","Bingkai: Neon Halo 💠"],["frm_glassring","Bingkai: Liquid Glass Ring 🫧"],["frm_circuitring","Bingkai: Cyber Circuit Ring 🔌"],["frm_voideclipse","Bingkai: Void Eclipse 🌑"],["frm_crimsonthorn","Bingkai: Crimson Thorn 🥀"],["frm_frostcrystal","Bingkai: Frost Crystal ❄️"],["frm_auroraorbit","Bingkai: Aurora Orbit 🌌"],["frm_starhalo","Bingkai: Celestial Starhalo ✨"],["frm_prismring","Bingkai: Holo Prism Ring 🌈"],["frm_emberring","Bingkai: Ember Phoenix Ring 🔥"],["cvr_sakura","Sampul: Sakura Mekar 🌸"],["cvr_thunder","Sampul: Badai Menggelegar 3D ⚡"],["cvr_cute","Sampul: Awan Gula-gula Imut 3D 🍬"],["cvr_gothic","Sampul: Bulan Gotik Aesthetic 3D 🌙"],["cvr_ghostfog","Sampul: Kabut Hantu Seram 👻"],["cvr_aurora","Sampul: Aurora Kutub 3D 🌌"],["cvr_ocean","Sampul: Laut Senja Bergelombang 🌊"],["cvr_galaxy","Sampul: Galaksi Spiral 3D 🪐"],["cvr_snowmoon","Sampul: Salju Malam Tenang 🌨️"],["cvr_neoncity","Sampul: Kota Neon Berhujan 🌃"],["cvr_fireflyforest","Sampul: Hutan Kunang-kunang 🌲"],["cvr_volcano","Sampul: Gunung Api Menyala 🌋"],["cvr_matrix","Sampul: Kode Hijau Jatuh 🟩"],["cvr_deepsea","Sampul: Laut Dalam Bergelembung 🫧"],["cvr_royalgold","Sampul: Mahkota Emas Mewah 👑"],["cvr_twilightpeak","Sampul: Puncak Senja Ungu 🏔️"],["cvr_glasswave","Sampul: Gelombang Kaca Cair 🌊"],["cvr_cybergrid","Sampul: Cakrawala Grid Siber 🕹️"],["cvr_blackhole","Sampul: Lubang Hitam Berputar 🕳️"],["cvr_sakuranight","Sampul: Sakura Malam Berbulan 🌸"],["cvr_crimsonmoon","Sampul: Bulan Merah Pekat 🌕"],["cvr_icecave","Sampul: Gua Kristal Es 🧊"],["cvr_stargazer","Sampul: Langit Bintang Jatuh 🌠"],["cvr_holoprism","Sampul: Prisma Holografik 💿"],["cvr_lavendermist","Sampul: Kabut Lavender Impian 💜"]];
  var BADGES=[["early","Pendengar awal"],["streak7","Streak 7 hari"],["streak30","Streak 30 hari"],["streak100","Streak 100 hari"],["listen10h","10 jam dengar"],["songs100","100 lagu"],["crown","👑 Mahkota"],["diamond","💎 Berlian"],["skull","💀 Tengkorak"],["ghost","👻 Hantu"],["devil","😈 Iblis"],["bolt","⚡ Petir"],["heart","💖 Imut"],["cat","😺 Kucing"],["alien","👽 Alien"],["dev","💻 Developer"],["dragon","🐉 Naga"],["clown","🤡 Badut"]];
  var ICON={
    home:'<path d="M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z"/>',
    users:'<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6"/><circle cx="17" cy="9" r="2.6"/><path d="M17 14c2.8 0 4.5 1.8 4.5 4.5"/>',
    fx:'<path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9zM19 16v5M16.5 18.5h5"/>',
    stat:'<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',
    send:'<path d="M21 3L3 10.5l7 2.5 2.5 7zM21 3L10 13"/>',
    key:'<circle cx="8" cy="15" r="4"/><path d="M11 12l9-9M16 7l3 3M14 9l2 2"/>'
  };
  function svg(name,cls){return '<svg class="'+(cls||"")+'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">'+ICON[name]+'</svg>'}
  var VF='<svg class="vf" viewBox="0 0 24 24"><path fill="#3b9bff" d="M12 1.5l2.6 1.9 3.2-.1 1 3 2.6 1.9-1 3.1 1 3.1-2.6 1.9-1 3-3.2-.1L12 22.5l-2.6-1.9-3.2.1-1-3L2.6 15.8l1-3.1-1-3.1 2.6-1.9 1-3 3.2.1z"/><path d="M8 12.2l2.8 2.8L16.3 9.3" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>';

  function $(id){return document.getElementById(id)}
  function el(tag,cls,text){var e=document.createElement(tag);if(cls)e.className=cls;if(text!=null)e.textContent=text;return e}
  function fmt(n){return Number(n||0).toLocaleString("id-ID")}
  function tok(){try{return localStorage.getItem(KEY)||""}catch(e){return ""}}
  function setTok(v){try{v?localStorage.setItem(KEY,v):localStorage.removeItem(KEY)}catch(e){}}
  function ago(iso){var s=(Date.now()-new Date(iso).getTime())/1000;if(s<90)return"baru saja";if(s<3600)return Math.round(s/60)+" mnt lalu";if(s<86400)return Math.round(s/3600)+" jam lalu";return Math.round(s/86400)+" hari lalu"}

  function api(path,body){
    var opt={headers:{authorization:"Bearer "+tok()},cache:"no-store"};
    if(body!==undefined){opt.method="POST";opt.headers["content-type"]="application/json";opt.body=JSON.stringify(body)}
    return fetch(path,opt).then(function(r){
      if(r.status===401&&path.indexOf("/admin/api/")===0&&path!=="/admin/api/login"){setTok("");show("login");$("err").textContent="Sesi berakhir, masuk lagi";throw new Error("401")}
      return r.json().then(function(j){if(!r.ok)throw new Error(j.error||("HTTP "+r.status));return j});
    });
  }
  function toast(msg){var t=el("div","toast",msg);document.body.appendChild(t);setTimeout(function(){t.remove()},2600)}
  function fail(e){if(e.message!=="401")toast(e.message||"Gagal")}

  // dialog konfirmasi buatan sendiri (WebView tidak menampilkan confirm() bawaan)
  function ask(title,text,okLabel,danger){
    return new Promise(function(res){
      var bg=el("div","sheetbg");var s=el("div","sheet");
      s.appendChild(el("h3",null,title));s.appendChild(el("div","hint",text));
      var ok=el("button","btn"+(danger?" danger":""),okLabel);var no=el("button","btn ghost","Batal");
      ok.onclick=function(){bg.remove();res(true)};no.onclick=function(){bg.remove();res(false)};
      s.appendChild(ok);s.appendChild(no);bg.appendChild(s);$("layer").appendChild(bg);
    });
  }

  function nameEl(u,tag){
    var n=el(tag||"span",u.fx?("fx-"+u.fx):"","@"+u.username);return n;
  }
  function userNameBox(u){
    var box=el("div","n");
    var fx=(u.effects||[])[0];
    box.appendChild(nameEl({username:u.username,fx:fx}));
    if(u.verified){var v=el("span");v.innerHTML=VF;box.appendChild(v)}
    return box;
  }

  /* ============ BERANDA ============ */
  function statCard(num,lbl,cls){
    var c=el("div","card stat");var r=el("div","row0");r.appendChild(el("div","num "+cls,fmt(num)));c.appendChild(r);c.appendChild(el("div","lbl",lbl));return c;
  }
  function viewHome(m){
    m.appendChild(el("div","eyebrow","Ringkasan"));var h1=el("h1",null,"Beranda");var lv=el("span","live");lv.innerHTML="<i></i>LIVE";h1.appendChild(lv);m.appendChild(h1);
    var box=el("div");m.appendChild(box);
    function load(){api("/admin/api/overview").then(function(d){box.textContent="";
      var hero=el("div","card hero");var l=el("div");l.appendChild(el("div","lbl","Total pengguna"));l.appendChild(el("div","num",fmt(d.accounts)));hero.appendChild(l);
      var ic=el("div","ico");ic.innerHTML=svg("users");hero.appendChild(ic);box.appendChild(hero);
      var g=el("div","grid");
      g.appendChild(statCard(d.verified,"Berverifikasi","c2"));
      g.appendChild(statCard(d.online,"Online (30 mnt)","c3"));
      g.appendChild(statCard(d.installs,"Perangkat aktif (30 hari)","c4"));
      g.appendChild(statCard(d.active_today,"Aktif hari ini","c1"));
      g.appendChild(statCard(d.banned,"Diblokir","c5"));
      box.appendChild(g);
      var st=el("div","card line");st.style.marginTop="12px";
      st.appendChild(el("div",null,"Sinkron app"));st.appendChild(el("span","pill","Terkonfigurasi"));box.appendChild(st);
      var st2=el("div","card line");st2.style.marginTop="12px";
      st2.appendChild(el("div",null,"Aktif 7 hari / baru hari ini"));st2.appendChild(el("b",null,fmt(d.active_7d)+" / "+fmt(d.new_today)));box.appendChild(st2);
      box.appendChild(el("h2",null,"Akun terbaru"));
      var rc=el("div","card");
      if(!d.recent.length)rc.appendChild(el("div","sub","Belum ada akun. Akun muncul setelah pemiliknya membuka app VIBELYS versi terbaru."));
      d.recent.forEach(function(u){rc.appendChild(userRow(u))});
      box.appendChild(rc);
    }).catch(function(){})}
    load();live=load;
  }

  /* ============ PENGGUNA ============ */
  var usersState={q:"",f:"all"};
  function userRow(u){
    var r=el("div","user");
    r.appendChild(el("div","av",u.username.charAt(0).toUpperCase()));
    var m=el("div","m");m.appendChild(userNameBox(u));
    var parts=[ago(u.last_seen)];if(u.version)parts.push("v"+u.version);if(u.device)parts.push(u.device);
    m.appendChild(el("div","s",parts.join(" · ")));r.appendChild(m);
    if(u.banned)r.appendChild(el("span","tag bad","Diblokir"));
    r.onclick=function(){openUser(u.username)};
    return r;
  }
  function viewUsers(m){
    m.appendChild(el("div","eyebrow","Akun terdaftar"));m.appendChild(el("h1",null,"Pengguna"));
    var q=el("input");q.placeholder="Cari @username";q.value=usersState.q;m.appendChild(q);
    var chips=el("div","chips");chips.style.margin="12px 0";
    [["all","Semua"],["online","Online"],["verified","Terverifikasi"],["effects","Punya efek"],["banned","Diblokir"]].forEach(function(f){
      var c=el("button","chip"+(usersState.f===f[0]?" on":""),f[1]);c.onclick=function(){usersState.f=f[0];render()};chips.appendChild(c);
    });
    m.appendChild(chips);
    var info=el("div","hint");m.appendChild(info);
    var list=el("div","card");m.appendChild(list);
    var timer=null,seen=null;
    function load(){
      api("/admin/api/users?limit=100&f="+usersState.f+"&q="+encodeURIComponent(usersState.q)).then(function(d){
        info.textContent=fmt(d.total)+" akun · real-time";list.textContent="";
        if(!d.users.length)list.appendChild(el("div","sub","Tidak ada akun yang cocok."));
        var now={};
        d.users.forEach(function(u){var r=userRow(u);now[u.username]=1;if(seen&&!seen[u.username])r.classList.add("fresh");list.appendChild(r)});
        if(seen&&Object.keys(now).some(function(k){return !seen[k]}))toast("Akun baru masuk!");
        seen=now;
      }).catch(fail);
    }
    q.oninput=function(){usersState.q=q.value;clearTimeout(timer);timer=setTimeout(load,300)};
    load();live=load;
  }

  function sw(label,checked){
    var l=el("label","sw");l.appendChild(el("span",null,label));
    var i=el("input");i.type="checkbox";i.checked=!!checked;l.appendChild(i);l.appendChild(el("span","k"));return {row:l,input:i};
  }
  function chipSet(pairs,selected,previewFx){
    var box=el("div","chips");var set={};selected.forEach(function(k){set[k]=1});
    pairs.forEach(function(p){
      var c=el("button","chip"+(set[p[0]]?" on":""));
      c.appendChild(el("span",previewFx?"fx-"+p[0]:null,p[1]));
      c.onclick=function(){if(set[p[0]]){delete set[p[0]];c.classList.remove("on")}else{set[p[0]]=1;c.classList.add("on")}};
      box.appendChild(c);
    });
    return {box:box,get:function(){return pairs.map(function(p){return p[0]}).filter(function(k){return set[k]})}};
  }

  function openUser(name){
    api("/admin/api/users?limit=5&q="+encodeURIComponent(name)).then(function(d){
      var u=d.users.filter(function(x){return x.username.toLowerCase()===name.toLowerCase()})[0];
      if(!u){toast("Akun tidak ditemukan");return}
      editor(u);
    }).catch(fail);
  }
  function editor(u){
    var bg=el("div","sheetbg");var s=el("div","sheet");bg.appendChild(s);
    bg.onclick=function(e){if(e.target===bg)bg.remove()};
    var h=el("h3");h.appendChild(userNameBox(u));s.appendChild(h);
    s.appendChild(el("div","hint","Daftar "+new Date(u.created).toLocaleDateString("id-ID")+" · terakhir aktif "+ago(u.last_seen)+(u.country?" · "+u.country:"")+(u.device?" · "+u.device:"")));
    var vf=sw("Centang biru (verified)",u.verified);
    s.appendChild(vf.row);
    s.appendChild(el("label","f","Tag (DEVELOPER, OWNER, ADMIN atau nama bebas, maks 6)"));
    var tagBox=el("div","two");var tagIn=el("input");tagIn.placeholder="contoh: DEVELOPER, Sahabat Zann";tagIn.value=(u.tags||[]).map(function(t){return t.n}).join(", ");tagBox.appendChild(tagIn);
    var tagColor=el("input");tagColor.type="color";tagColor.value="#8e8e93";tagColor.title="Warna tag baru";tagColor.style.cssText="width:56px;height:44px;padding:4px;flex:none";tagBox.appendChild(tagColor);s.appendChild(tagBox);
    s.appendChild(el("div","hint","Warna di kotak kanan dipakai untuk tag baru. Tag yang sudah ada tetap memakai warnanya."));
    var presets=el("div");["DEVELOPER","OWNER","ADMIN"].forEach(function(p){var b=el("button","btn",p);b.type="button";b.style.cssText="margin:4px 4px 0 0;padding:6px 10px;width:auto";b.onclick=function(){var cur=tagIn.value.split(",").map(function(x){return x.trim()}).filter(Boolean);if(cur.indexOf(p)<0)cur.push(p);tagIn.value=cur.join(", ")};presets.appendChild(b)});s.appendChild(presets);
    // Warna tiap tag yang sudah ada (owner bebas memilih).
    var tagColors={};(u.tags||[]).forEach(function(t){
      var row=el("div","two");var nm=el("div","hint",t.n);nm.style.flex="1";var ci=el("input");ci.type="color";ci.value=t.c||"#8e8e93";ci.style.cssText="width:56px;height:40px;padding:4px;flex:none";
      tagColors[t.n.toLowerCase()]=ci;row.appendChild(nm);row.appendChild(ci);s.appendChild(row)});
    s.appendChild(el("label","f","Centang biru (0 = tidak ada, 1 = centang verifikasi standar)"));var ck=el("input");ck.type="number";ck.min="0";ck.max="1";ck.value=u.checks||0;s.appendChild(ck);
    s.appendChild(el("label","f","Warna centang (bebas)"));
    var ckRow=el("div","two");var ckColor=el("input");ckColor.type="color";ckColor.value=u.check_color||"#1d9bf0";ckColor.style.cssText="width:56px;height:44px;padding:4px;flex:none";
    var ckReset=el("button","btn ghost","Biru bawaan");ckReset.type="button";ckReset.style.cssText="margin:0;width:auto;padding:10px 14px";var ckUse=!!u.check_color;
    ckColor.oninput=function(){ckUse=true};ckReset.onclick=function(){ckUse=false;ckColor.value="#1d9bf0"};
    ckRow.appendChild(ckColor);ckRow.appendChild(ckReset);s.appendChild(ckRow);
    var rs=sw("Reset pemilik akun (HP/instalasi mana pun bisa klaim ulang di sinkron berikutnya)",false);s.appendChild(rs.row);
    s.appendChild(el("label","f","Pemulihan akun (lupa password)"));
    var emIn=el("input");emIn.type="email";emIn.placeholder="Email pemulihan pemilik akun";s.appendChild(emIn);
    var emHint=el("div","hint","");s.appendChild(emHint);
    api("/admin/api/recover",{username:u.username,info:true}).then(function(r){emIn.value=r.email||"";emHint.textContent=r.email?("Email tersimpan"+(r.verified?" (terverifikasi)":"")):"Belum ada email."}).catch(function(){});
    var emSave=el("button","btn ghost","Simpan email");emSave.type="button";emSave.onclick=function(){
      api("/admin/api/recover",{username:u.username,email:emIn.value}).then(function(r){emHint.textContent="Email tersimpan: "+r.email;toast("Email disimpan")}).catch(fail)};s.appendChild(emSave);
    var mk=el("button","btn ghost","Buat kode pemulihan (berlaku 24 jam)");mk.type="button";mk.onclick=function(){
      api("/admin/api/recover",{username:u.username,make_code:true}).then(function(r){
        ask("Kode pemulihan @"+u.username,"Kode: "+r.code+"  (berlaku "+r.expires_hours+" jam, sekali pakai). Berikan ke pemilik akun. Di app: layar Masuk > Lupa password > Saya sudah punya kode.","Tutup",false);
      }).catch(fail)};s.appendChild(mk);
    s.appendChild(el("label","f","Efek nama"));var fx=chipSet(EFFECTS,u.effects,true);s.appendChild(fx.box);
    s.appendChild(el("label","f","Badge"));var bd=chipSet(BADGES,u.badges,false);s.appendChild(bd.box);
    s.appendChild(el("label","f","Pendengar ke- / Peringkat bulan ini"));
    var two=el("div","two");var ln=el("input");ln.type="number";ln.min="1";ln.placeholder="Pendengar ke-";ln.value=u.listener_no||"";
    var rk=el("input");rk.type="number";rk.min="1";rk.placeholder="Peringkat #";rk.value=u.rank||"";two.appendChild(ln);two.appendChild(rk);s.appendChild(two);
    if(ME.role==="owner"){
      s.appendChild(el("label","f","API Streak (khusus owner, langsung berlaku tanpa menekan Simpan)"));
      var fl=u.flame||null;
      var flInfo=el("div","hint",fl?("Sekarang: "+fl.v+" hari"+(fl.l?" · "+fl.l:"")+" · gaya "+fl.s):"Belum ada API Streak dari owner.");s.appendChild(flInfo);
      var flRow=el("div","two");
      var flVal=el("input");flVal.type="number";flVal.min="0";flVal.max="99999";flVal.placeholder="Angka hari beruntun";flVal.value=fl?fl.v:"";
      var flStyle=el("select");[["auto","Otomatis (ikut angka)"],["orange","Oranye"],["blue","Api biru"],["purple","Plasma ungu"],["gold","Emas"],["rainbow","Pelangi"]].forEach(function(o){var op=el("option",null,o[1]);op.value=o[0];flStyle.appendChild(op)});
      flStyle.value=fl?fl.s:"auto";flRow.appendChild(flVal);flRow.appendChild(flStyle);s.appendChild(flRow);
      var flLabel=el("input");flLabel.maxLength=16;flLabel.placeholder="Tulisan lencana (maks 16 huruf, boleh kosong)";flLabel.value=fl?(fl.l||""):"";s.appendChild(flLabel);
      function flSend(body,okMsg){
        body.username=u.username;
        return api("/admin/api/flame",body).then(function(r){
          fl=r.flame;flVal.value=fl?fl.v:"";flStyle.value=fl?fl.s:"auto";flLabel.value=fl?(fl.l||""):"";
          flInfo.textContent=fl?("Sekarang: "+fl.v+" hari"+(fl.l?" · "+fl.l:"")+" · gaya "+fl.s):"API Streak dipadamkan.";
          toast(okMsg);
        }).catch(fail);
      }
      var flGive=el("button","btn","Beri API Streak");flGive.type="button";flGive.onclick=function(){
        var v=Number(flVal.value);if(!(v>0)){toast("Isi angka hari lebih dari 0");return}
        flSend({value:v,style:flStyle.value,label:flLabel.value},"API Streak diberikan ke @"+u.username);
      };s.appendChild(flGive);
      var flQuick=el("div");[[-10,"-10"],[-1,"-1"],[1,"+1"],[10,"+10"],[100,"+100"]].forEach(function(q){
        var b=el("button","btn ghost",q[1]);b.type="button";b.style.cssText="margin:4px 4px 0 0;padding:6px 14px;width:auto";
        b.onclick=function(){flSend({delta:q[0]},"Angka diubah");};flQuick.appendChild(b)});s.appendChild(flQuick);
      var flClear=el("button","btn ghost","Padamkan API Streak");flClear.type="button";flClear.onclick=function(){
        ask("Padamkan API Streak @"+u.username+"?","Api pemberian owner dicabut dan kartu kembali ke hitungan biasa.","Padamkan",true).then(function(ok){
          if(ok)flSend({clear:true},"API Streak dipadamkan")});
      };s.appendChild(flClear);
    }
    s.appendChild(el("label","f","Catatan (hanya admin)"));var note=el("input");note.maxLength=200;note.value=u.note||"";s.appendChild(note);
    var save=el("button","btn","Simpan");s.appendChild(save);
    save.onclick=function(){
      save.disabled=true;
      api("/admin/api/user",{username:u.username,verified:vf.input.checked,
        tags:tagIn.value.split(",").map(function(x){return x.trim()}).filter(Boolean).map(function(n){var old=(u.tags||[]).filter(function(t){return t.n.toLowerCase()===n.toLowerCase()})[0];var picked=tagColors[n.toLowerCase()];return {n:n,c:(picked&&picked.value)||(old&&old.c)||tagColor.value}}),checks:Number(ck.value)||0,check_color:ckUse?ckColor.value:"",reset_secret:rs.input.checked,effects:fx.get(),badges:bd.get(),listener_no:ln.value||null,rank:rk.value||null,note:note.value}).then(function(){
        toast("Tersimpan. Masuk ke app saat dibuka berikutnya.");bg.remove();render();
      }).catch(function(e){save.disabled=false;fail(e)});
    };
    s.appendChild(el("label","f",u.banned?"Akun ini diblokir":"Blokir akun"));
    if(u.banned){
      if(u.ban_reason)s.appendChild(el("div","hint","Alasan: "+u.ban_reason));
      var ub=el("button","btn ghost","Buka blokir");ub.onclick=function(){
        api("/admin/api/user",{username:u.username,banned:false}).then(function(){toast("Blokir dibuka");bg.remove();render()}).catch(fail)};
      s.appendChild(ub);
    }else{
      var why=el("input");why.placeholder="Alasan (tampil ke pengguna)";why.maxLength=200;s.appendChild(why);
      var bb=el("button","btn danger","Blokir @"+u.username);bb.onclick=function(){
        ask("Blokir @"+u.username+"?","Pengguna ini tidak bisa memakai app sampai blokir dibuka. Berlaku saat app tersambung ke internet.","Blokir",true).then(function(ok){
          if(!ok)return;api("/admin/api/user",{username:u.username,banned:true,ban_reason:why.value}).then(function(){toast("Diblokir");bg.remove();render()}).catch(fail)});
      };s.appendChild(bb);
    }
    var del=el("button","btn ghost","Hapus data akun dari server");del.style.color="var(--bad)";del.onclick=function(){
      ask("Hapus @"+u.username+"?","Data akun di server dihapus (efek, badge, centang, blokir). Pemiliknya bisa terdaftar ulang saat membuka app.","Hapus",true).then(function(ok){
        if(!ok)return;api("/admin/api/user/delete",{username:u.username}).then(function(){toast("Dihapus");bg.remove();render()}).catch(fail)});
    };s.appendChild(del);
    $("layer").appendChild(bg);
  }

  /* ============ EFEK ============ */
  function viewFx(m){
    m.appendChild(el("div","eyebrow","Tampilan username"));m.appendChild(el("h1",null,"Efek"));
    m.appendChild(el("div","hint","Efek, centang biru, dan badge hanya bisa diberikan dari sini. Pengguna memilih efek yang sudah diberikan lewat Edit profil."));
    var g=el("div","card");EFFECTS.forEach(function(e){
      var r=el("div","note");var b=el("b","fx-"+e[0],"@VIBELYS");b.style.fontSize="22px";r.appendChild(b);r.appendChild(el("span","sub",e[1]));g.appendChild(r);
    });m.appendChild(g);
    m.appendChild(el("h2",null,"Beri cepat ke satu akun"));
    var c=el("div","card");var un=el("input");un.placeholder="@username penerima";c.appendChild(un);
    var pick=el("div","chips");pick.style.marginTop="12px";var sel={};
    EFFECTS.forEach(function(e){var b=el("button","chip");b.appendChild(el("span","fx-"+e[0],e[1]));
      b.onclick=function(){if(sel[e[0]]){delete sel[e[0]];b.classList.remove("on")}else{sel[e[0]]=1;b.classList.add("on")}};pick.appendChild(b)});
    c.appendChild(pick);
    var give=el("button","btn","Beri efek terpilih"),take=el("button","btn ghost","Cabut efek terpilih"),vfb=el("button","btn ghost","Beri centang biru");
    c.appendChild(give);c.appendChild(take);c.appendChild(vfb);m.appendChild(c);
    function lookup(){
      var n=un.value.trim().replace(/^@/,"");if(!n){toast("Isi username dulu");return Promise.reject(new Error("401"))}
      return api("/admin/api/users?limit=5&q="+encodeURIComponent(n)).then(function(d){
        var u=d.users.filter(function(x){return x.username.toLowerCase()===n.toLowerCase()})[0];
        if(!u){toast("Akun tidak ditemukan");throw new Error("401")}return u});
    }
    function chosen(){return Object.keys(sel)}
    give.onclick=function(){if(!chosen().length){toast("Pilih efek dulu");return}
      lookup().then(function(u){var set=u.effects.slice();chosen().forEach(function(k){if(set.indexOf(k)<0)set.push(k)});
        return api("/admin/api/user",{username:u.username,effects:set}).then(function(){toast("Efek diberikan ke @"+u.username)})}).catch(fail)};
    take.onclick=function(){if(!chosen().length){toast("Pilih efek dulu");return}
      lookup().then(function(u){var set=u.effects.filter(function(k){return chosen().indexOf(k)<0});
        return api("/admin/api/user",{username:u.username,effects:set}).then(function(){toast("Efek dicabut dari @"+u.username)})}).catch(fail)};
    vfb.onclick=function(){lookup().then(function(u){return api("/admin/api/user",{username:u.username,verified:true}).then(function(){toast("@"+u.username+" kini terverifikasi")})}).catch(fail)};
  }

  /* ============ SIARAN ============ */
  function viewSend(m){
    m.appendChild(el("div","eyebrow","Push · Notifikasi HP"));m.appendChild(el("h1",null,"Kirim notifikasi"));
    var c=el("div","card");
    c.appendChild(el("div","hint","Muncul sebagai notifikasi di HP pengguna saat app tersambung (dicek tiap sekitar 15 menit dan saat app dibuka)."));
    c.appendChild(el("label","f","Penerima"));
    var target="user";var ch=el("div","chips");
    var un=el("input");un.placeholder="@username penerima";
    [["user","Satu akun"],["all","Semua akun"],["verified","Terverifikasi"]].forEach(function(t){
      var b=el("button","chip"+(t[0]===target?" on":""),t[1]);b.onclick=function(){target=t[0];[].forEach.call(ch.children,function(x){x.classList.remove("on")});b.classList.add("on");un.style.display=target==="user"?"":"none"};ch.appendChild(b)});
    c.appendChild(ch);un.style.marginTop="12px";c.appendChild(un);
    var title=el("input");title.placeholder="Judul notifikasi";title.maxLength=80;title.style.marginTop="12px";c.appendChild(title);
    var body=el("textarea");body.placeholder="Isi notifikasi";body.maxLength=300;body.style.marginTop="12px";c.appendChild(body);
    var cnt=el("div","hint","0/300");c.appendChild(cnt);
    var go=el("button","btn","Tinjau notifikasi");go.disabled=true;c.appendChild(go);
    function chk(){cnt.textContent=body.value.length+"/300";go.disabled=!(title.value.trim()&&body.value.trim()&&(target!=="user"||un.value.trim()))}
    title.oninput=body.oninput=un.oninput=chk;ch.onclick=chk;
    go.onclick=function(){
      var who=target==="user"?"@"+un.value.trim().replace(/^@/,""):({all:"semua akun",staff:"semua staf",verified:"semua akun terverifikasi"})[target];
      ask("Kirim ke "+who+"?","“"+title.value.trim()+"”\n"+body.value.trim(),"Kirim").then(function(ok){
        if(!ok)return;go.disabled=true;
        api("/admin/api/notify",{target:target,username:un.value,title:title.value,body:body.value}).then(function(){
          toast("Terkirim");title.value="";body.value="";chk();loadHist();
        }).catch(function(e){fail(e);chk()});
      });
    };
    m.appendChild(c);
    m.appendChild(el("h2",null,"Riwayat siaran"));var hist=el("div","card");m.appendChild(hist);
    function loadHist(){api("/admin/api/notifications").then(function(d){
      hist.textContent="";if(!d.notifications.length)hist.appendChild(el("div","sub","Belum ada siaran."));
      d.notifications.forEach(function(n){
        var r=el("div","note");var b=el("b",null,n.title);r.appendChild(b);r.appendChild(el("div",null,n.body));
        var who=n.target==="user"?"@"+n.username_lc:({all:"Semua akun",staff:"Staf",verified:"Terverifikasi"})[n.target];
        var meta=el("div","sub",who+" · "+ago(n.ts)+" · ");var x=el("a",null,"hapus");x.style.cssText="color:var(--bad);cursor:pointer";
        x.onclick=function(){api("/admin/api/notifications/delete",{id:n.id}).then(loadHist).catch(fail)};meta.appendChild(x);r.appendChild(meta);hist.appendChild(r)});
    }).catch(fail)}
    loadHist();
  }

  /* ============ STATISTIK ============ */
  var LABELS={launches:"Aplikasi dibuka",plays:"Lagu diputar",zanntube_open:"VIBELYS Tube dibuka",flag_discord:"Discord Rich Presence",flag_autoupdate:"Cek pembaruan otomatis",flag_lyrics_translate:"Terjemah lirik",flag_crossfade:"Crossfade",flag_spotify:"Spotify tersambung",flag_downloads:"Punya unduhan"};
  function label(k){return LABELS[k]||LABELS["flag_"+k]||k}
  function bars(parent,rows,nameFn){
    var box=el("div","card");parent.appendChild(box);
    if(!rows||!rows.length){box.appendChild(el("div","sub","Belum ada data"));return}
    var max=Math.max.apply(null,rows.map(function(r){return r.n}))||1;
    rows.forEach(function(r){var row=el("div","row");row.appendChild(el("div","k",nameFn?nameFn(r.k):String(r.k)));
      var bgx=el("div","barbg");var b=el("div","bar");b.style.width=Math.max(4,r.n/max*100)+"%";bgx.appendChild(b);row.appendChild(bgx);row.appendChild(el("div","n",fmt(r.n)));box.appendChild(row)});
  }
  function chart(parent,series){
    var card=el("div","card");var NS="http://www.w3.org/2000/svg";var s=document.createElementNS(NS,"svg");
    s.setAttribute("class","ch");s.setAttribute("viewBox","0 0 300 120");s.setAttribute("preserveAspectRatio","none");
    var map={};series.forEach(function(r){map[r.day]=r.n});var days=[];var now=Date.now();
    for(var i=29;i>=0;i--)days.push(new Date(now-i*86400000).toISOString().slice(0,10));
    var vals=days.map(function(d){return map[d]||0});var max=Math.max.apply(null,vals.concat([1]));var w=10;
    vals.forEach(function(v,i){var h=v/max*100;var r=document.createElementNS(NS,"rect");
      r.setAttribute("x",i*w+1);r.setAttribute("width",w-2);r.setAttribute("y",110-h);r.setAttribute("height",Math.max(h,v>0?2:.5));
      r.setAttribute("rx","1.5");r.setAttribute("fill",v>0?"#8b7bff":"#2a3050");
      var t=document.createElementNS(NS,"title");t.textContent=days[i]+": "+v;r.appendChild(t);s.appendChild(r)});
    card.appendChild(s);parent.appendChild(card);
  }
  function viewStats(m){
    m.appendChild(el("div","eyebrow","Pemakaian anonim"));m.appendChild(el("h1",null,"Statistik"));
    var box=el("div");m.appendChild(box);
    api("/admin/api/stats").then(function(d){
      var g=el("div","grid");g.style.marginTop="0";
      [[d.totals.users,"Total perangkat (sepanjang waktu)","c4"],[d.totals.dau,"Aktif hari ini","c1"],[d.totals.wau,"Aktif 7 hari","c3"],[d.totals.mau,"Aktif 30 hari","c2"],[d.totals.new_today,"Baru hari ini","c1"],[d.totals.new_7d,"Baru 7 hari","c3"]]
        .forEach(function(x){g.appendChild(statCard(x[0],x[1],x[2]))});box.appendChild(g);
      box.appendChild(el("h2",null,"Aktif harian (30 hari)"));chart(box,d.dau_series);
      box.appendChild(el("h2",null,"Baru per hari (30 hari)"));chart(box,d.new_series);
      box.appendChild(el("h2",null,"Fitur dipakai (30 hari)"));bars(box,d.flags,label);
      box.appendChild(el("h2",null,"Aktivitas (30 hari)"));bars(box,d.features.filter(function(r){return r.k.indexOf("flag_")!==0}),label);
      box.appendChild(el("h2",null,"Versi aplikasi"));bars(box,d.versions);
      box.appendChild(el("h2",null,"Versi Android"));bars(box,d.sdks,function(k){return k?"API "+k:"?"});
      box.appendChild(el("h2",null,"Perangkat"));bars(box,d.devices);
      box.appendChild(el("h2",null,"Negara"));bars(box,d.countries);
      box.appendChild(el("h2",null,"Bahasa"));bars(box,d.langs);
      box.appendChild(el("h2",null,"Crash dikelompokkan (30 hari)"));bars(box,d.crash_groups);
      box.appendChild(el("h2",null,"Crash terbaru"));var cc=el("div","card");box.appendChild(cc);
      if(!d.crashes.length)cc.appendChild(el("div","sub","Tidak ada crash"));
      d.crashes.forEach(function(c){var de=el("details");de.appendChild(el("summary",null,c.message||"(tanpa pesan)"));
        de.appendChild(el("div","sub",c.ts.replace("T"," ").slice(0,16)+" · v"+(c.version||"?")+" · "+(c.device||"?")+" · API "+(c.sdk||"?")));
        de.appendChild(el("pre",null,c.trace||""));cc.appendChild(de)});
    }).catch(fail);
  }

  /* ============ AKSES (khusus owner) ============ */
  var PERM_LABEL={users:"Ubah pengguna (centang, badge, efek, tag)",ban:"Blokir / buka blokir",delete:"Hapus akun",recover:"Pemulihan akun & email",notify:"Kirim siaran",stats:"Lihat statistik"};
  function viewAccess(m){
    m.appendChild(el("div","eyebrow","Khusus owner"));m.appendChild(el("h1",null,"Akses admin"));
    m.appendChild(el("div","hint","Atur siapa yang boleh masuk panel ini dan apa yang boleh mereka lakukan. Mereka masuk cukup dengan username, tanpa kunci admin."));
    var box=el("div");m.appendChild(box);
    var add=el("button","btn","+ Tambah admin / staf");m.appendChild(add);
    function load(){api("/admin/api/admins").then(function(d){box.textContent="";var card=el("div","card");box.appendChild(card);
      d.admins.forEach(function(a){
        var r=el("div","user");r.appendChild(el("div","av",a.username.charAt(0).toUpperCase()));
        var mm=el("div","m");mm.appendChild(el("div","n","@"+a.username));
        mm.appendChild(el("div","s",(a.role==="owner"?"Owner":a.role==="admin"?"Admin":"Staf")+(a.active?"":" · nonaktif")+(a.has_pin?" · PIN":"")+(a.env?" · utama":"")));
        r.appendChild(mm);r.appendChild(el("span","tag "+(a.role==="owner"?"on":""),a.role));
        r.onclick=function(){editAdmin(a,d)};card.appendChild(r);
      });
      add.onclick=function(){editAdmin(null,d)};
    }).catch(fail)}
    load();
    function editAdmin(a,d){
      var bg=el("div","sheetbg");var s=el("div","sheet");bg.appendChild(s);
      s.appendChild(el("h3",null,a?("@"+a.username):"Tambah admin / staf"));
      var un=el("input");un.placeholder="Username (harus sudah punya akun VIBELYS)";un.autocapitalize="none";if(a){un.value=a.username;un.disabled=true}s.appendChild(un);
      s.appendChild(el("label","f","Peran"));
      var role=el("select");[["admin","Admin"],["staff","Staf"],["owner","Owner (akses penuh)"]].forEach(function(o){var op=el("option",null,o[1]);op.value=o[0];role.appendChild(op)});
      role.value=a?a.role:"staff";if(a&&a.env)role.disabled=true;s.appendChild(role);
      s.appendChild(el("label","f","Izin"));
      var perms=[];var pbox=el("div");s.appendChild(pbox);
      function drawPerms(sel){pbox.textContent="";perms=[];d.all_perms.forEach(function(p){var x=sw(PERM_LABEL[p]||p,sel.indexOf(p)>=0);x.row.dataset.p=p;pbox.appendChild(x.row);perms.push([p,x.input])})}
      drawPerms(a?a.perms:(d.defaults.staff||[]));
      role.onchange=function(){if(role.value==="owner")drawPerms(d.all_perms);else drawPerms(d.defaults[role.value]||[])};
      var act=sw("Aktif",a?a.active:true);s.appendChild(act.row);
      s.appendChild(el("label","f","PIN (opsional, 4-12 angka)"));
      var pin=el("input");pin.type="password";pin.inputMode="numeric";pin.placeholder=a&&a.has_pin?"Kosongkan = tidak diubah. Ketik 0 untuk hapus":"Tanpa PIN, username saja cukup";s.appendChild(pin);
      s.appendChild(el("div","hint","Tips: pasang PIN supaya orang lain yang tahu username ini tidak bisa masuk."));
      var save=el("button","btn","Simpan");save.onclick=function(){
        var body={username:un.value.trim(),role:role.value,active:act.input.checked,perms:perms.filter(function(x){return x[1].checked}).map(function(x){return x[0]}),revoke_sessions:true};
        if(pin.value==="0")body.pin="";else if(pin.value)body.pin=pin.value;
        api("/admin/api/admins",body).then(function(){bg.remove();toast("Tersimpan");load()}).catch(fail)};
      s.appendChild(save);
      if(a&&!a.env){var del=el("button","btn danger","Cabut akses");del.onclick=function(){ask("Cabut akses @"+a.username+"?","Dia tidak bisa masuk panel lagi.","Cabut",true).then(function(ok){if(!ok)return;api("/admin/api/admins/delete",{username:a.username}).then(function(){bg.remove();toast("Akses dicabut");load()}).catch(fail)})};s.appendChild(del)}
      var cl=el("button","btn ghost","Tutup");cl.onclick=function(){bg.remove()};s.appendChild(cl);
      bg.onclick=function(e){if(e.target===bg)bg.remove()};$("layer").appendChild(bg);
    }
    m.appendChild(el("h2",null,"Tes pengiriman email"));
    var mc=el("div","card");m.appendChild(mc);
    var te=el("input");te.placeholder="Kirim email uji ke...";te.type="email";mc.appendChild(te);
    var tb=el("button","btn ghost","Kirim email uji");var tr=el("div","hint");
    tb.onclick=function(){api("/admin/api/mail-test",{to:te.value}).then(function(r){tr.textContent=r.ok?"Terkirim. Cek kotak masuk / spam.":("Gagal: "+(r.error||"?")+"\nBrevo: "+(r.config.brevo?"ada":"kosong")+" · Resend: "+(r.config.resend?"ada":"kosong")+" · Relay Gmail: "+(r.config.relay?"ada":"kosong")+" · MAIL_FROM: "+(r.config.from?"ada":"kosong"))}).catch(fail)};
    mc.appendChild(tb);mc.appendChild(tr);
  }

  /* ============ KERANGKA ============ */
  var ME={username:"",role:"",perms:[]};
  function can(p){return ME.role==="owner"||ME.perms.indexOf(p)>=0}
  var ALL_TABS=[["home","Beranda","home",viewHome,null],["users","Pengguna","users",viewUsers,null],["fx","Efek","fx",viewFx,"users"],["stats","Statistik","stat",viewStats,"stats"],["send","Siaran","send",viewSend,"notify"],["access","Akses","key",viewAccess,"owner"]];
  function tabs(){return ALL_TABS.filter(function(t){return !t[4]||(t[4]==="owner"?ME.role==="owner":can(t[4]))})}
  var cur="home";var live=null;
  setInterval(function(){if(live&&!document.hidden&&!document.querySelector(".sheetbg"))live()},3000);
  function render(){
    live=null;var m=$("main");m.textContent="";var nav=$("nav");nav.textContent="";
    tabs().forEach(function(t){var b=el("button",t[0]===cur?"on":"");b.innerHTML=svg(t[2])+"<span>"+t[1]+"</span>";
      b.onclick=function(){cur=t[0];window.scrollTo(0,0);render()};nav.appendChild(b);if(t[0]===cur)t[3](m)});
  }
  function show(w){$("login").className=w==="login"?"":"hidden";$("app").className=w==="app"?"":"hidden"}
  function start(){
    api("/admin/api/me").then(function(m){ME=m;$("who").textContent=(m.role==="owner"?"Owner":m.role==="admin"?"Admin":"Staf")+" · @"+m.username;
      if(!tabs().some(function(t){return t[0]===cur}))cur="home";show("app");render()})
    .catch(function(e){if(e.message!=="401"){show("login");$("err").textContent="Gagal memuat: "+e.message}});
  }
  var keyMode=false;
  $("usekey").onclick=function(){keyMode=!keyMode;$("key").className=keyMode?"":"hidden";$("usekey").textContent=keyMode?"Pakai username saja":"Pakai kunci admin"};
  $("go").onclick=function(){
    $("err").textContent="";
    var body={username:$("usr").value.trim()};
    if(keyMode)body.key=$("key").value.trim();
    if(!$("pin").classList.contains("hidden"))body.pin=$("pin").value.trim();
    if(!body.username&&!body.key){$("err").textContent="Isi username dulu";return}
    fetch("/admin/api/login",{method:"POST",headers:{"content-type":"application/json"},body:JSON.stringify(body)})
      .then(function(r){return r.json().then(function(j){return{ok:r.ok,j:j}})})
      .then(function(x){
        if(x.ok&&x.j.token){setTok(x.j.token);$("key").value="";$("pin").value="";start();return}
        if(x.j.error==="pin_required"){$("pin").className="";$("pin").focus();$("err").textContent="Masukkan PIN admin";return}
        $("err").textContent=x.j.error||"Gagal masuk";
      }).catch(function(){$("err").textContent="Tidak bisa tersambung ke server"});
  };
  ["usr","pin","key"].forEach(function(i){$(i).onkeydown=function(e){if(e.key==="Enter")$("go").click()}});
  $("out").onclick=function(){fetch("/admin/api/logout",{method:"POST",headers:{authorization:"Bearer "+tok()}}).catch(function(){});setTok("");show("login")};
  if(tok())start();else show("login");
})();
</script>
</body>
</html>`;
