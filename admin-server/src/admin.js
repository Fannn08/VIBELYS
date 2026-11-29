// Halaman panel admin. Isinya statis; data diambil dari /admin/api/stats memakai token admin.
export const ADMIN_HTML = String.raw`<!doctype html>
<html lang="id">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<title>ZANN MUSIC Admin</title>
<style>
:root{--bg:#0b0b10;--card:#16161d;--line:#25252f;--text:#f2f2f7;--mute:#8e8e9a;--acc:#ff4d5e;--ok:#34c759}
*{box-sizing:border-box}
body{margin:0;background:var(--bg);color:var(--text);font:15px/1.45 system-ui,-apple-system,Segoe UI,Roboto,sans-serif;padding:16px;padding-bottom:48px}
h1{font-size:20px;margin:4px 0 2px}
.sub{color:var(--mute);font-size:13px;margin-bottom:16px}
.grid{display:grid;grid-template-columns:repeat(2,1fr);gap:10px}
@media(min-width:700px){.grid{grid-template-columns:repeat(3,1fr)}.wrap{max-width:900px;margin:auto}}
.card{background:var(--card);border:1px solid var(--line);border-radius:18px;padding:14px 16px}
.num{font-size:28px;font-weight:700;letter-spacing:-.5px}
.lbl{color:var(--mute);font-size:12px;text-transform:uppercase;letter-spacing:.6px}
h2{font-size:13px;color:var(--mute);text-transform:uppercase;letter-spacing:.8px;margin:24px 4px 8px}
.row{display:flex;align-items:center;gap:10px;padding:7px 0;border-bottom:1px solid var(--line)}
.row:last-child{border:0}
.row .k{flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.row .n{color:var(--mute);font-variant-numeric:tabular-nums}
.bar{height:6px;background:var(--acc);border-radius:3px;opacity:.85}
.barbg{width:90px;height:6px;background:var(--line);border-radius:3px;flex:none}
svg{width:100%;height:120px;display:block}
input,button{font:inherit;border-radius:14px;border:1px solid var(--line);background:var(--card);color:var(--text);padding:12px 14px;width:100%}
button{background:var(--text);color:var(--bg);font-weight:600;margin-top:10px;cursor:pointer}
button.ghost{background:transparent;color:var(--mute);border-color:var(--line);width:auto;padding:6px 12px;margin:0}
pre{white-space:pre-wrap;word-break:break-all;font-size:11px;color:var(--mute);margin:8px 0 0;max-height:220px;overflow:auto}
details{border-bottom:1px solid var(--line);padding:8px 0}
details:last-child{border:0}
summary{cursor:pointer}
.err{color:var(--acc);margin-top:8px;min-height:18px}
.hidden{display:none}
.top{display:flex;justify-content:space-between;align-items:flex-start}
</style>
</head>
<body>
<div class="wrap">
  <div id="login" class="hidden">
    <h1>ZANN MUSIC Admin</h1>
    <div class="sub">Masukkan token admin</div>
    <input id="tok" type="password" placeholder="Token admin" autocomplete="current-password">
    <button id="go">Masuk</button>
    <div class="err" id="err"></div>
  </div>
  <div id="app" class="hidden">
    <div class="top">
      <div><h1>ZANN MUSIC Admin</h1><div class="sub" id="gen"></div></div>
      <button class="ghost" id="out">Keluar</button>
    </div>
    <div class="grid" id="cards"></div>
    <h2>Pengguna aktif harian (30 hari)</h2><div class="card"><svg id="dauChart" viewBox="0 0 300 120" preserveAspectRatio="none"></svg></div>
    <h2>Pengguna baru per hari (30 hari)</h2><div class="card"><svg id="newChart" viewBox="0 0 300 120" preserveAspectRatio="none"></svg></div>
    <h2>Fitur dipakai (30 hari, jumlah pengguna)</h2><div class="card" id="flags"></div>
    <h2>Aktivitas (30 hari)</h2><div class="card" id="features"></div>
    <h2>Versi aplikasi</h2><div class="card" id="versions"></div>
    <h2>Versi Android (API)</h2><div class="card" id="sdks"></div>
    <h2>Perangkat</h2><div class="card" id="devices"></div>
    <h2>Negara</h2><div class="card" id="countries"></div>
    <h2>Bahasa</h2><div class="card" id="langs"></div>
    <h2>Crash dikelompokkan (30 hari)</h2><div class="card" id="crashGroups"></div>
    <h2>Crash terbaru</h2><div class="card" id="crashes"></div>
  </div>
</div>
<script>
(function(){
  var $=function(id){return document.getElementById(id)};
  var KEY="zann_admin_token";
  var LABELS={launches:"Aplikasi dibuka",plays:"Lagu diputar",zanntube_open:"ZannTube dibuka",
    flag_discord:"Discord Rich Presence",flag_autoupdate:"Cek pembaruan otomatis",flag_lyrics_translate:"Terjemah lirik",
    flag_crossfade:"Crossfade",flag_spotify:"Spotify tersambung",flag_downloads:"Punya unduhan"};
  function label(k){return LABELS[k]||LABELS["flag_"+k]||k}
  function tok(){try{return localStorage.getItem(KEY)||""}catch(e){return ""}}
  function setTok(v){try{v?localStorage.setItem(KEY,v):localStorage.removeItem(KEY)}catch(e){}}
  function el(tag,cls,text){var e=document.createElement(tag);if(cls)e.className=cls;if(text!=null)e.textContent=text;return e}
  function fmt(n){return Number(n||0).toLocaleString("id-ID")}

  function card(parent,num,lbl){var c=el("div","card");c.appendChild(el("div","num",fmt(num)));c.appendChild(el("div","lbl",lbl));parent.appendChild(c)}

  function list(id,rows,nameFn){
    var box=$(id);box.textContent="";
    if(!rows||!rows.length){box.appendChild(el("div","sub","Belum ada data"));return}
    var max=Math.max.apply(null,rows.map(function(r){return r.n}))||1;
    rows.forEach(function(r){
      var row=el("div","row");
      row.appendChild(el("div","k",nameFn?nameFn(r.k):String(r.k)));
      var bg=el("div","barbg");var b=el("div","bar");b.style.width=Math.max(4,r.n/max*100)+"%";bg.appendChild(b);row.appendChild(bg);
      row.appendChild(el("div","n",fmt(r.n)));
      box.appendChild(row);
    });
  }

  function chart(id,series){
    var svg=$(id);svg.textContent="";
    var NS="http://www.w3.org/2000/svg";
    // isi 30 hari penuh (hari kosong = 0)
    var map={};series.forEach(function(r){map[r.day]=r.n});
    var days=[];var now=Date.now();
    for(var i=29;i>=0;i--){days.push(new Date(now-i*86400000).toISOString().slice(0,10))}
    var vals=days.map(function(d){return map[d]||0});
    var max=Math.max.apply(null,vals.concat([1]));
    var w=300/30;
    vals.forEach(function(v,i){
      var h=v/max*100;
      var r=document.createElementNS(NS,"rect");
      r.setAttribute("x",i*w+1);r.setAttribute("width",w-2);
      r.setAttribute("y",110-h);r.setAttribute("height",Math.max(h,v>0?2:0.5));
      r.setAttribute("rx","1.5");r.setAttribute("fill",v>0?"#ff4d5e":"#25252f");
      var t=document.createElementNS(NS,"title");t.textContent=days[i]+": "+v;r.appendChild(t);
      svg.appendChild(r);
    });
    var tx=document.createElementNS(NS,"text");tx.setAttribute("x","2");tx.setAttribute("y","10");tx.setAttribute("fill","#8e8e9a");tx.setAttribute("font-size","9");tx.textContent="maks "+max;svg.appendChild(tx);
  }

  function crashes(rows){
    var box=$("crashes");box.textContent="";
    if(!rows.length){box.appendChild(el("div","sub","Tidak ada crash \u{1F389}"));return}
    rows.forEach(function(c){
      var d=el("details");
      var s=el("summary",null,(c.message||"(tanpa pesan)"));
      d.appendChild(s);
      d.appendChild(el("div","sub",c.ts.replace("T"," ").slice(0,16)+" · v"+(c.version||"?")+" · "+(c.device||"?")+" · API "+(c.sdk||"?")));
      d.appendChild(el("pre",null,c.trace||""));
      box.appendChild(d);
    });
  }

  function render(d){
    $("gen").textContent="Diperbarui "+new Date(d.generated).toLocaleString("id-ID");
    var c=$("cards");c.textContent="";
    card(c,d.totals.users,"Total pengguna");
    card(c,d.totals.dau,"Aktif hari ini");
    card(c,d.totals.new_today,"Baru hari ini");
    card(c,d.totals.wau,"Aktif 7 hari");
    card(c,d.totals.mau,"Aktif 30 hari");
    card(c,d.totals.new_7d,"Baru 7 hari");
    chart("dauChart",d.dau_series);chart("newChart",d.new_series);
    list("flags",d.flags,label);
    list("features",d.features.filter(function(r){return r.k.indexOf("flag_")!==0}),label);
    list("versions",d.versions);
    list("sdks",d.sdks,function(k){return k?"API "+k:"?"});
    list("devices",d.devices);list("countries",d.countries);list("langs",d.langs);
    list("crashGroups",d.crash_groups);
    crashes(d.crashes);
  }

  function show(which){$("login").className=which==="login"?"":"hidden";$("app").className=which==="app"?"":"hidden"}

  function load(){
    fetch("/admin/api/stats",{headers:{authorization:"Bearer "+tok()},cache:"no-store"}).then(function(r){
      if(r.status===401){setTok("");show("login");$("err").textContent="Token salah";return null}
      if(!r.ok)throw new Error("HTTP "+r.status);return r.json();
    }).then(function(d){if(d){show("app");render(d)}}).catch(function(e){show("login");$("err").textContent="Gagal memuat: "+e.message});
  }

  $("go").onclick=function(){setTok($("tok").value.trim());$("err").textContent="";load()};
  $("tok").onkeydown=function(e){if(e.key==="Enter")$("go").click()};
  $("out").onclick=function(){setTok("");show("login")};
  if(tok()){load()}else{show("login")}
})();
</script>
</body>
</html>`;
