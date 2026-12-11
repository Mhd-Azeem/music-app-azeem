(() => {
  const DEFAULT_API = 'https://jiosaavn-api.azeemzahira111.workers.dev/api/';
  const ACTIVATION_API = 'https://activation-api.azeemzahira111.workers.dev/';
  const installationId = localStorage.getItem('azmusic.installationId') || crypto.randomUUID();
  localStorage.setItem('azmusic.installationId', installationId);
  const stations = [
    ['Shakthi FM','Tamil · 103.9 / 104.1 FM','https://mbc.thestreamtech.com:8086/stream'],
    ['Sooriyan FM','Tamil · 103.4 / 103.6 FM','https://radio.lotustechnologieslk.net:8006/'],
    ['Vasantham FM','Tamil · 102.6 / 102.8 FM','https://cp12.serverse.com/proxy/vasanthamfm?mp=/stream'],
    ['SLBC Tamil National','Tamil · 102.1 / 102.3 FM','https://stream-32.zeno.fm/xekhrn4zetzuv'],
    ['Hiru FM','Sinhala · 96.1 / 96.3 FM','https://radio.lotustechnologieslk.net:2020/stream/hirufmgarden/stream/1/'],
    ['Shaa FM','Sinhala · 90.9 / 91.1 FM','https://radio.lotustechnologieslk.net:2020/stream/shaafmgarden'],
    ['Neth FM','Sinhala · 94.8 / 95.0 FM','https://cp11.serverse.com/proxy/nethfm/stream'],
    ['Gold FM','English · 93.0 / 93.2 FM','https://radio.lotustechnologieslk.net:2020/stream/goldfmgarden'],
    ['Sun FM','English · 98.7 / 98.9 FM','https://radio.lotustechnologieslk.net:2020/stream/sunfmgarden']
  ].map(([name, details, stream], i) => ({ id:`radio-${i}`, name, details, stream }));

  const read = (key, fallback) => { try { return JSON.parse(localStorage.getItem(`azmusic.${key}`)) ?? fallback; } catch { return fallback; } };
  const save = (key, value) => localStorage.setItem(`azmusic.${key}`, JSON.stringify(value));
  const state = {
    page: location.hash.slice(1) || 'home',
    api: localStorage.getItem('azmusic.api') || DEFAULT_API,
    favorites: read('favorites', []), recent: read('recent', []), playlists: read('playlists', []),
    plays: read('plays', {}), listenMs: read('listenMs', 0), queue: [], index: -1, active: null, radio: false,
    shuffle:!!read('settings',{shuffle:false}).shuffle, repeat:Number(read('settings',{repeat:0}).repeat)||0,
    searchTimer: 0, searchSeq: 0, activation: read('activation', {email:'',status:'NOT_ACTIVATED'}),
    activationVerifiedAt: 0, activationBusy: false, activationTab: 'login',
    experience: read('experience','NORMAL'), theme: read('theme','CLASSIC'),
    visualTheme: read('visualTheme','SOLID'), accentColor: read('accentColor',null),
    settings: read('settings',{autoPlayNext:true,volume:1,playbackSpeed:1,visualizer:false})
  };
  const $ = s => document.querySelector(s);
  const page = $('#page'), audio = $('#audio'), player = $('#player');
  audio.volume=Number(state.settings.volume??1);audio.playbackRate=Number(state.settings.playbackSpeed??1);
  const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, char => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[char]));
  const formatTime = seconds => { if (!Number.isFinite(seconds)) return '0:00'; const n=Math.max(0,Math.floor(seconds)); return `${Math.floor(n/60)}:${String(n%60).padStart(2,'0')}`; };
  const art = track => track?.albumArtUrl || track?.image || '';
  const decodeText = value => { const node=document.createElement('textarea'); let text=String(value??''); for(let i=0;i<3;i++){node.innerHTML=text;const decoded=node.value;if(decoded===text)break;text=decoded;} return text; };
  const isLiked = id => state.favorites.some(t => t.id === id);
  const toast = message => { const node=$('#toast'); node.textContent=message; node.classList.add('show'); clearTimeout(toast.timer); toast.timer=setTimeout(()=>node.classList.remove('show'),2200); };
  const apiUrl = (path, params={}) => { const url=new URL(path, state.api.endsWith('/') ? state.api : `${state.api}/`); Object.entries(params).forEach(([k,v])=>url.searchParams.set(k,v)); return url; };
  async function fetchJson(path, params) {
    const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),12000);
    try{const response=await fetch(apiUrl(path, params), { headers: { accept:'application/json' },signal:controller.signal });
      if(!response.ok)throw new Error(`Music service returned ${response.status}`);
      return await response.json();
    }catch(error){throw new Error(error.name==='AbortError'?'Music request timed out. Please retry.':error.message||'Music service is unreachable. Please retry.');}finally{clearTimeout(timer);}
  }
  function normalize(song) {
    const images=song.image || [];
    const downloads=song.downloadUrl || [];
    const primary=song.artists?.primary || song.artists?.all || [];
    const bestImage=images.find(x=>/500|high/i.test(x.quality||'')) || images.at(-1) || images[0];
    const stream=downloads.find(x=>/320|high/i.test(x.quality||'')) || downloads.at(-1) || downloads[0];
    return { id:String(song.id), name:decodeText(song.name)||'Unknown song', artistName:primary.map(a=>decodeText(a.name)).filter(Boolean).join(', ')||'Unknown artist', albumName:decodeText(song.album?.name)||'', albumArtUrl:bestImage?.url||bestImage?.link||'', audioUrl:stream?.url||stream?.link||'', durationSeconds:Number(song.duration)||0, language:decodeText(song.language)||'' };
  }
  function trackCard(track, index) {
    const safe=escapeHtml(JSON.stringify(track).replace(/</g,'\\u003c'));
    return `<article class="music-card" data-play="${index}" data-track='${safe}' role="button" tabindex="0" aria-label="Play ${escapeHtml(track.name)}"><img class="cover" loading="lazy" decoding="async" src="${escapeHtml(art(track))}" alt="${escapeHtml(track.name)} cover" onerror="this.style.visibility='hidden'"><div class="music-meta"><strong title="${escapeHtml(track.name)}">${escapeHtml(track.name)}</strong><small title="${escapeHtml(track.artistName)}">${escapeHtml(track.artistName)}</small><div class="track-actions"><button class="icon-btn ${isLiked(track.id)?'liked':''}" data-like="${escapeHtml(track.id)}" aria-label="${isLiked(track.id)?'Remove from':'Add to'} favorites">${isLiked(track.id)?'♥':'♡'}</button><button class="icon-btn" data-add="${escapeHtml(track.id)}" aria-label="Add to playlist">＋</button><button class="play-card" data-play="${index}" data-track='${safe}' aria-label="Play ${escapeHtml(track.name)}">▶</button></div></div></article>`;
  }
  function trackRow(track,index) {
    const safe=escapeHtml(JSON.stringify(track).replace(/</g,'\\u003c'));
    return `<article class="track-row" data-play="${index}" data-track='${safe}' tabindex="0" role="button" aria-label="Play ${escapeHtml(track.name)}"><img loading="lazy" decoding="async" src="${escapeHtml(art(track))}" alt="" onerror="this.style.visibility='hidden'"><div class="track-row-info"><strong>${escapeHtml(track.name)}</strong><small>${escapeHtml(track.artistName)}</small></div><button class="icon-btn ${isLiked(track.id)?'liked':''}" data-like="${escapeHtml(track.id)}" aria-label="Toggle favorite">${isLiked(track.id)?'♥':'♡'}</button><button class="icon-btn" data-add="${escapeHtml(track.id)}" aria-label="Add to playlist">＋</button><span class="row-play" aria-hidden="true">▶</span></article>`;
  }
  function renderTracks(tracks, title='Tracks', layout='list') {
    if (!tracks?.length) return `<div class="empty-state"><strong>No ${escapeHtml(title.toLowerCase())} yet</strong>Play a song or search the catalog to get started.</div>`;
    return layout==='carousel'?`<div class="music-grid">${tracks.map(trackCard).join('')}</div>`:`<div class="track-list">${tracks.map(trackRow).join('')}</div>`;
  }
  function setPage(name) {
    state.page=name; location.hash=name;
    document.body.classList.toggle('radio-mode',name==='radio');
    document.querySelectorAll('[data-page]').forEach(button=>button.classList.toggle('active',button.dataset.page===name));
    renderPage();
  }
  function header(title, subtitle='') { return `<h1 class="page-title">${title}</h1>${subtitle?`<p class="subhead">${subtitle}</p>`:''}`; }
  function section(title, subtitle='', action='') { return `<div class="section-head"><div><h2>${title}</h2>${subtitle?`<p>${subtitle}</p>`:''}</div>${action}</div>`; }

  async function renderHome() {
    const languages=['All','Tamil','Hindi','English','Malayalam','Telugu'];
    page.innerHTML=`<div class="genre-chips">${languages.map((name,i)=>`<button class="genre-chip ${i===0?'selected':''}" data-language="${name}">${i===0?'✓　':''}${name}</button>`).join('')}</div>
      ${section('Quick picks')}<div id="quickPicks" class="quick-grid"><p class="loading"><span class="inline-spinner" aria-hidden="true"></span> Loading music…</p></div>
      ${section('To get you started')}<div id="starterTracks"></div>
      ${state.recent.length?`${section('Recently played')}${renderTracks(state.recent.slice(0,10),'recently played')}`:''}
      ${state.favorites.length?`${section('Favorites')}${renderTracks(state.favorites.slice(0,10),'favorites')}`:''}
      <div class="footer-note">Music catalog provided by the configured JioSaavn API. Playback history stays on this device.</div>`;
    const seq=++state.searchSeq;
    try {
      const json=await fetchJson('search/songs',{query:'Tamil hits',page:0,limit:10});
      if(seq!==state.searchSeq||state.page!=='home')return;
      const tracks=(json.data?.results||[]).map(normalize).filter(t=>t.audioUrl);
      const quick=$('#quickPicks'), starter=$('#starterTracks');
      if(quick)quick.innerHTML=tracks.slice(0,6).map((track,i)=>`<button class="quick-card" data-track='${escapeHtml(JSON.stringify(track))}' data-play-quick="${i}"><img loading="lazy" decoding="async" src="${escapeHtml(art(track))}" alt="" onerror="this.style.visibility='hidden'"><span>${escapeHtml(track.name)}</span></button>`).join('');
      if(starter)starter.innerHTML=renderTracks(tracks.slice(0,10),'popular songs','carousel');
    } catch(error) { if(state.page==='home'){const quick=$('#quickPicks');if(quick)quick.innerHTML=`<p class="loading error-text">${escapeHtml(error.message)} <button class="text-btn" data-page="search">Search songs</button></p>`;} }
  }
  function renderSearch() {
    page.innerHTML=`${header('Search','Explore songs from the AZ Music catalog.')}<label class="searchbar"><span>⌕</span><input id="searchInput" type="search" placeholder="Songs, artists, albums…" autocomplete="off" aria-label="Search songs"></label><div id="searchResults"><div class="empty-state"><strong>What do you want to hear?</strong>Search by song title or artist name.</div></div>`;
    $('#searchInput').addEventListener('input', event=>{ clearTimeout(state.searchTimer); const query=event.target.value.trim(); if(query.length<2){$('#searchResults').innerHTML='<div class="empty-state"><strong>What do you want to hear?</strong>Enter at least two characters.</div>';return;} $('#searchResults').innerHTML='<p class="loading"><span class="inline-spinner" aria-hidden="true"></span> Finding your music…</p>'; state.searchTimer=setTimeout(()=>searchTracks(query),280); });
    $('#searchInput').focus({preventScroll:true});
  }
  async function searchTracks(query) {
    const seq=++state.searchSeq;
    try { const json=await fetchJson('search/songs',{query,page:0,limit:30}); if(seq!==state.searchSeq||state.page!=='search')return; const tracks=(json.data?.results||[]).map(normalize).filter(t=>t.audioUrl); $('#searchResults').innerHTML=tracks.length?`${section(`${tracks.length} results`,escapeHtml(query))}${renderTracks(tracks)}`:'<div class="empty-state"><strong>No matches found</strong>Try another title or artist.</div>'; }
    catch(error){ if(seq===state.searchSeq)$('#searchResults').innerHTML=`<div class="empty-state error-text"><strong>Couldn’t search right now</strong>${escapeHtml(error.message)}. Check your connection or API address in settings.</div>`; }
  }
  function renderLibrary(tab='Favorites') {
    const tabs=['Favorites','Recently Played','Playlists'];
    const content=tab==='Favorites'?renderTracks(state.favorites,'favorites'):tab==='Recently Played'?renderTracks(state.recent,'recent plays'):`<div class="section-head"><div><h2>Your playlists</h2><p>Saved on this device</p></div><button class="primary-btn" id="createPlaylist">＋ New playlist</button></div>${state.playlists.length?state.playlists.map((list,i)=>`<button class="history-row playlist-row" data-playlist="${i}"><span class="station-emblem">♫</span><div><strong>${escapeHtml(list.name)}</strong><small>${list.tracks.length} songs</small></div><span>›</span></button>`).join(''):'<div class="empty-state"><strong>No playlists yet</strong>Create one and save your favorite songs.</div>'}`;
    page.innerHTML=`${header('Library','Your collections and recent listening.') }<div class="tabs">${tabs.map(name=>`<button class="tab-btn ${name===tab?'active':''}" data-library-tab="${name}">${name}</button>`).join('')}</div>${content}`;
  }
  function renderRadio() {
    page.innerHTML=`<div class="radio-toolbar"><details class="experience-switch"><summary>AzRadioFM</summary><div class="experience-options"><button type="button" data-page="home">AzMusic</button><button type="button" data-page="radio">AzRadioFM</button></div></details></div>${header('Stations','Choose a station and listen live.')}<div class="tabs"><button class="tab-btn active" data-radio-filter="All">Sri Lanka</button><button class="tab-btn" data-radio-filter="Tamil">Tamil</button><button class="tab-btn" data-radio-filter="Sinhala">Sinhala</button><button class="tab-btn" data-radio-filter="English">English</button></div><div id="stationGrid" class="station-grid">${stations.map((s,i)=>`<article class="station-card" data-language="${s.details.split(' · ')[0]}"><div class="station-emblem">◉</div><strong>${escapeHtml(s.name)}</strong><small>${escapeHtml(s.details)}</small><button class="primary-btn" data-radio="${i}">▶ Listen live</button></article>`).join('')}</div><p class="footer-note">Live streams are supplied by station providers. Availability may vary by region and network.</p>`;
  }
  function renderReplay() {
    const plays=Object.values(state.plays).sort((a,b)=>b.count-a.count);
    const topSong=plays[0]?.track;
    const artists={}; plays.forEach(p=>{const name=p.track.artistName||'Unknown artist';artists[name]=(artists[name]||0)+p.count;});
    const topArtist=Object.entries(artists).sort((a,b)=>b[1]-a[1])[0];
    const hours=(state.listenMs/3600000);
    const minutes=Math.floor(state.listenMs/60000);
    page.innerHTML=`<div class="replay-hero"><div class="eyebrow">AZ MUSIC · YOUR LISTENING STORY</div><h1>Your Replay</h1><p>Your favorite tracks, artists, and listening minutes come together in a shareable poster-inspired recap. Your stats stay on this device.</p><button class="pill-cta" id="shareReplay">Share your Replay&nbsp; ↗</button></div>
      <div class="replay-grid">
        <article class="replay-card"><div class="replay-number">01 · YOUR TIME</div><div class="replay-value">${minutes.toLocaleString()}<small style="font-size:15px"> min</small></div><div class="replay-label">spent listening in this browser</div></article>
        <article class="replay-card"><div class="replay-number">02 · TOP ARTIST</div><div class="replay-value" style="font-size:clamp(22px,3vw,34px)">${escapeHtml(topArtist?.[0]||'—')}</div><div class="replay-label">${topArtist?`${topArtist[1]} plays`:'Your story is just starting'}</div></article>
        <article class="replay-card replay-wide"><div class="replay-number">03 · ON REPEAT</div><div class="replay-artist">${topSong?`<img class="artist-avatar" src="${escapeHtml(art(topSong))}" alt="" onerror="this.style.visibility='hidden'">`:''}<div><div class="replay-value" style="font-size:clamp(23px,3.2vw,38px)">${escapeHtml(topSong?.name||'Your next favorite')}</div><div class="replay-label">${escapeHtml(topSong?.artistName||'Play a song to add it to Replay')}</div></div></div></article>
        <article class="replay-card"><div class="replay-number">04 · TOTAL PLAYS</div><div class="replay-value">${Object.values(state.plays).reduce((sum,p)=>sum+p.count,0)}</div><div class="replay-label">songs played</div></article>
        <article class="replay-card"><div class="replay-number">05 · TIME ON MUSIC</div><div class="replay-value">${hours.toFixed(hours<10?1:0)}<small style="font-size:15px"> hrs</small></div><div class="replay-label">of music, your way</div></article>
        <article class="replay-card replay-wide" style="min-height:130px;display:flex;align-items:center;gap:18px"><img src="icons/azmusic-waveform-v6.svg" alt="AZ Music" style="width:54px;height:54px"><div><div class="replay-number">AZ MUSIC</div><div class="replay-label" style="font-size:16px;margin-top:9px;color:var(--ink)">Your sound. Your story.</div></div></article>
      </div><p class="footer-note">Replay starts counting when you listen in this browser. It does not import your Android app’s listening history. Use the share button to share this page.</p>`;
  }
  function exportBackup() {
    const backup={format:'azmusic-pwa-backup',version:1,exportedAt:new Date().toISOString(),favorites:state.favorites,recent:state.recent,playlists:state.playlists,plays:state.plays,listenMs:state.listenMs,settings:state.settings,experience:state.experience,theme:state.theme,visualTheme:state.visualTheme,accentColor:state.accentColor};
    const blob=new Blob([JSON.stringify(backup,null,2)],{type:'application/json'}),url=URL.createObjectURL(blob),link=document.createElement('a');
    link.href=url;link.download='azmusic-pwa-backup.json';link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);toast('Backup exported');
  }
  async function importBackup(file) {
    if(!file)return;
    try {
      const data=JSON.parse(await file.text());
      if(data.format!=='azmusic-pwa-backup'||data.version!==1||!Array.isArray(data.favorites)||!Array.isArray(data.playlists))throw new Error('This is not an AZ Music PWA backup.');
      if(!confirm('Restore this backup? It will replace this browser’s favorites, playlists and Replay data.'))return;
      state.favorites=data.favorites;state.recent=Array.isArray(data.recent)?data.recent:[];state.playlists=data.playlists;state.plays=data.plays&&typeof data.plays==='object'?data.plays:{};state.listenMs=Number(data.listenMs)||0;
      if(data.settings&&typeof data.settings==='object')state.settings={...state.settings,...data.settings};
      if(['NORMAL','MINIMAL'].includes(data.experience))state.experience=data.experience;
      if(typeof data.theme==='string')state.theme=data.theme;if(typeof data.visualTheme==='string')state.visualTheme=data.visualTheme;if(/^#[0-9a-f]{6}$/i.test(data.accentColor||''))state.accentColor=data.accentColor;
      for(const key of ['favorites','recent','playlists','plays','listenMs','settings','experience','theme','visualTheme','accentColor'])save(key,state[key]);
      renderSettings();toast('Backup restored');
    } catch(error) { alert(error.message||'Could not restore this backup.'); }
  }
  function renderSettings() {
    const select=(id,label,options,value)=>`<label class="setting-control" for="${id}"><span>${label}</span><select id="${id}">${options.map(([v,name])=>`<option value="${v}">${name}</option>`).join('')}</select></label>`;
    const toggle=(key,label,description,checked)=>`<label class="setting-row"><span><strong>${label}</strong><small>${description}</small></span><input type="checkbox" data-setting="${key}" ${checked?'checked':''}><i aria-hidden="true"></i></label>`;
    const category=(title,description,content,open=false)=>`<details class="settings-group" ${open?'open':''}><summary><span><strong>${title}</strong><small>${description}</small></span><b aria-hidden="true">⌄</b></summary><div class="settings-group-content">${content}</div></details>`;
    const themes=['CLASSIC','MARVEL','PINK','BLACK','GREY','OCEAN','SUNSET','LIQUID','LIQUID_PURPLE','LIQUID_ROSE'].map(t=>[t,t.replaceAll('_',' ')]);
    const appearance=`<div class="settings-card icon-preview-card"><div class="icon-preview"><img src="icons/azmusic-waveform-v6.svg" alt="AZ Music waveform app icon"><div><strong>AZ Music</strong><small>Default APK waveform icon</small></div></div><p class="setting-note">The page logo updates automatically. Android may keep an installed PWA shortcut’s old icon; remove and install AZ Music again to refresh that shortcut.</p><button class="secondary-btn" id="updatePwa">Refresh app files</button></div>${select('experienceMode','App mode',[['NORMAL','Normal'],['MINIMAL','Minimal']],state.experience)}${select('themeMode','Color theme',themes,state.theme)}${select('visualThemeMode','Interface style',[['SOLID','Solid'],['LIQUID','Liquid'],['GLASSMORPHISM','Glassmorphism'],['NEOMORPHISM','Neomorphism'],['AMOLED','AMOLED'],['ALBUM_ADAPTIVE','Album Adaptive'],['AURORA','Aurora']],state.visualTheme)}<label class="setting-color" for="accentColor"><span>Accent color</span><input id="accentColor" type="color" value="${escapeHtml(state.accentColor||'#19b5fe')}"></label>${toggle('animateTransitions','Animate interface changes','Use gentle transitions between pages and controls.',state.settings.animateTransitions!==false)}<div class="settings-card"><h3>App icon</h3><p class="setting-note">This PWA uses the same default green waveform icon as the APK. A browser-installed home-screen icon may need a reinstall before it changes.</p><button class="secondary-btn" id="reinstallHint">How to update the home-screen icon</button></div>`;
    const playback=`<div class="settings-card"><h3>Smart Queue</h3>${toggle('autoPlayNext','Automatically play the next queued song','Continue through the selected list when a song ends.',state.settings.autoPlayNext!==false)}<div class="settings-inline"><label for="repeatMode">Repeat</label><select id="repeatMode"><option value="0">Off</option><option value="1">Repeat queue</option><option value="2">Repeat one</option></select></div><label class="setting-row"><span><strong>Shuffle</strong><small>Play songs in a random order.</small></span><input type="checkbox" id="shuffleMode" ${state.shuffle?'checked':''}><i aria-hidden="true"></i></label></div><div class="settings-card"><h3>Gapless playback</h3><p class="setting-note">Automatic queue advance is controlled above. The browser cannot guarantee the APK’s native gapless transition between remote streams.</p><span class="setting-status">Browser managed</span></div><div class="settings-card"><h3>Crossfade</h3><label class="range-setting"><span>Crossfade <b>Unavailable in this browser player</b></span><input type="range" min="0" max="8" value="0" disabled></label><p class="setting-note">The APK can blend two audio streams. The PWA player cannot overlap its cross-origin music streams.</p></div><div class="settings-card"><h3>Now Playing visualizer</h3>${toggle('visualizer','Show animated waveform','Displays a visual animation while music plays; it does not read or record audio.',!!state.settings.visualizer)}</div>`;
    const totalPlays=Object.values(state.plays).reduce((sum,p)=>sum+(Number(p.count)||0),0);
    const data=`<div class="settings-card"><h3>Downloads</h3><p class="setting-note">No offline audio downloads are stored by this PWA. ${state.favorites.length} favorites, ${state.recent.length} recent songs and ${state.playlists.length} playlists are saved in this browser.</p><p class="setting-note">Downloaded song files and Android MediaStore access belong to the APK.</p></div><div class="settings-card"><h3>Stream cache</h3><p class="setting-note">Offline audio caching is unavailable for the browser’s music streams. Your favorites, playlists and Replay are stored locally in this browser.</p></div><div class="settings-card"><h3>Statistics</h3><p class="setting-note">${totalPlays} plays · ${Math.floor(state.listenMs/60000)} listening minutes</p><button class="secondary-btn" id="openReplay">View listening statistics</button><button class="text-btn" id="clearStats">Clear listening history</button></div><div class="settings-card"><h3>Backup & restore</h3><p class="setting-note">Export or restore this browser’s favorites, playlists and Replay data. This does not alter your Android app data.</p><div class="button-row"><button class="secondary-btn" id="exportBackup">Export backup</button><button class="secondary-btn" id="importBackup">Restore backup</button><input id="backupFile" type="file" accept="application/json,.json" hidden></div></div>`;
    const audioSettings=`<div class="settings-card"><h3>Playback output</h3><label class="range-setting"><span>Volume <b id="volumeValue">${Math.round(state.settings.volume*100)}%</b></span><input type="range" min="0" max="100" value="${Math.round(state.settings.volume*100)}" data-setting="volume"></label><div class="settings-inline">${select('playbackSpeed','Playback speed',[[0.75,'0.75×'],[0.9,'0.9×'],[1,'Normal'],[1.1,'1.1×'],[1.25,'1.25×'],[1.5,'1.5×']],state.settings.playbackSpeed||1)}</div></div><div class="settings-card"><h3>Equalizer</h3><p class="setting-note">The APK controls the device audio effects and equalizer. Browsers do not expose that system equalizer to a PWA.</p><label class="disabled-setting">Equalizer presets <select disabled><option>Unavailable in PWA</option></select></label></div><div class="settings-card"><h3>Volume booster</h3><p class="setting-note">The PWA can control playback volume up to the browser’s normal 100% limit. The APK’s audio booster is Android-only.</p><label class="disabled-setting">Volume booster <input type="checkbox" disabled></label></div>`;
    const account=`<div class="settings-card"><h3>Email activation</h3><p class="setting-note">${escapeHtml(state.activation.email||'No email signed in')} · ${escapeHtml(state.activation.status)}</p><button class="secondary-btn" data-page="activation">Manage email activation</button>${state.activation.email?'<button class="text-btn" id="logoutActivation">Log out</button>':''}</div><details class="settings-card"><summary><strong>Music service</strong><small>Advanced catalog endpoint</small></summary><label class="setting-control" for="apiInput"><span>JioSaavn API base URL</span><input id="apiInput" value="${escapeHtml(state.api)}" spellcheck="false"></label><button id="saveApi" class="secondary-btn">Save address</button></details><div class="settings-card"><h3>About AZ Music</h3><p class="setting-note">Your music. Your world. Replay and library data stay in this browser and are separate from the APK.</p></div>`;
    page.innerHTML=`${header('Settings','AZ Music controls, organized like the APK settings.')}<div class="settings-overview"><img src="icons/azmusic-waveform-v6.svg" alt=""><div><strong>AZ MUSIC</strong><small>${state.experience==='MINIMAL'?'Minimal':'Normal'} mode · ${escapeHtml(state.theme.replaceAll('_',' '))} theme</small></div></div><div class="settings-sections">${category('Appearance & Interface','App icon, theme, colors and layout',appearance)}${category('Playback','Smart Queue, repeat, gapless and Now Playing',playback)}${category('Library & Data','Downloads, stream cache, statistics and backups',data)}${category('Audio','Equalizer, output volume and playback speed',audioSettings)}${category('System & Account','Email activation, music service and app information',account)}</div><p class="footer-note">Settings are saved in this browser. The APK and PWA keep separate settings and music data.</p>`;
    $('#experienceMode').value=state.experience;$('#themeMode').value=state.theme;$('#visualThemeMode').value=state.visualTheme;$('#playbackSpeed').value=String(state.settings.playbackSpeed||1);$('#repeatMode').value=String(state.repeat);$('#shuffleMode').checked=state.shuffle;
  }
  function renderActivation(message='') {
    const record=state.activation;
    page.innerHTML=`<div class="activation-screen"><div class="activation-heading"><img src="icons/azmusic-waveform-v6.svg" alt=""><h1>Email Activation</h1><p>Your music. Your world.</p></div><div class="activation-card">${record.email?`<h2>${escapeHtml(record.status==='ACTIVE'?'Access active':record.status==='PENDING'?'Approval pending':record.status==='EXPIRED'?'Access expired':'Access unavailable')}</h2><p>${escapeHtml(record.email)}</p><p>${record.status==='PENDING'?'Your request is awaiting admin approval.':record.status==='ACTIVE'?'Your music is ready.':'Contact the administrator or submit a new request.'}</p><button class="primary-btn" id="checkActivation">Check status</button><button class="text-btn" id="logoutActivation">Use another email</button>`:`<div class="tabs"><button class="tab-btn ${state.activationTab==='login'?'active':''}" data-activation-tab="login">Login</button><button class="tab-btn ${state.activationTab==='register'?'active':''}" data-activation-tab="register">Register</button></div><h2>${state.activationTab==='login'?'Welcome back':'Request access'}</h2><form id="activationForm"><label for="activationEmail">Email address</label><input id="activationEmail" type="email" required autocomplete="email" placeholder="you@example.com"><button class="primary-btn" type="submit" ${state.activationBusy?'disabled':''}>${state.activationBusy?'Please wait…':state.activationTab==='login'?'Check access':'Request activation'}</button></form>`}<p class="activation-message" role="status">${state.activationBusy?'<span class="inline-spinner" aria-hidden="true"></span>':''}${escapeHtml(message)}</p></div><button class="text-btn" data-page="radio">Open Radio FM</button></div>`;
  }
  async function activationRequest(path, options={}) {
    const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),15000);
    try{const response=await fetch(new URL(path,ACTIVATION_API),{...options,cache:'no-store',signal:controller.signal});
      const data=await response.json();if(!response.ok)throw new Error(data.error||`Activation service returned ${response.status}`);
      state.activation=data.activation;state.activationVerifiedAt=Date.now();save('activation',state.activation);return data.activation;
    }catch(error){throw new Error(error.name==='AbortError'?'Activation request timed out. Please retry.':error.message||'Activation service is unreachable. Please retry.');}finally{clearTimeout(timer);}
  }
  async function verifyActivation(force=false) {
    const record=state.activation;
    if(!record.email)return false;
    if(!force&&state.activationVerifiedAt&&Date.now()-state.activationVerifiedAt<60000&&record.status==='ACTIVE'&&(!record.expirationDate||record.expirationDate>Date.now()))return true;
    try { const url=new URL('activation/status',ACTIVATION_API);url.searchParams.set('email',record.email);url.searchParams.set('deviceId',installationId);const updated=await activationRequest(url);return updated.status==='ACTIVE'&&(!updated.expirationDate||updated.expirationDate>Date.now()); }
    catch(error){audio.pause();renderActivation(error.message||'Activation status could not be verified.');return false;}
  }
  function renderNowPlaying() {
    const track=state.active;
    if(!track){document.body.style.removeProperty('--now-artwork');page.innerHTML=`<div class="now-toolbar"><button class="icon-btn" data-page="home" aria-label="Close">⌄</button><strong>Now Playing</strong></div><div class="empty-state"><strong>Nothing is playing</strong>Choose a song from Home or Search first.</div>`;return;}
    const artwork=art(track)||'icons/azmusic-waveform-v6.svg';
    document.body.style.setProperty('--now-artwork',`url("${new URL(artwork,location.href).href.replaceAll('"','%22')}")`);
    page.innerHTML=`<div class="now-swipe-handle" aria-label="Swipe down to minimize"><i></i></div><div class="now-toolbar"><button class="icon-btn" id="collapseNow" aria-label="Collapse player">⌄</button><strong>Now Playing</strong><button class="icon-btn" data-page="library" aria-label="Open library">⋮</button></div><div class="now-content"><img class="now-art" src="${escapeHtml(artwork)}" alt="${escapeHtml(track.name)} album art">${state.settings.visualizer?`<div id="npVisualizer" class="np-visualizer" aria-label="Animated playback waveform">${Array.from({length:22},()=>'<i></i>').join('')}</div>`:''}<div class="now-track-info"><div><strong>${escapeHtml(track.name)}</strong><small>${escapeHtml(track.artistName)}</small></div><button id="npFavorite" class="icon-btn ${isLiked(track.id)?'liked':''}" aria-label="Favorite">${isLiked(track.id)?'♥':'♡'}</button></div><input id="nowSeek" class="now-seek" type="range" min="0" max="100" value="0" aria-label="Seek song"><div class="now-times"><span id="nowElapsed">0:00</span><span id="nowDuration">${formatTime(audio.duration||track.durationSeconds)}</span></div><div class="now-controls"><button id="npShuffle" class="icon-btn ${state.shuffle?'liked':''}" aria-label="Shuffle">⤨</button><button id="npPrev" aria-label="Previous track">|◀</button><button id="npPlay" class="np-play" aria-label="Play">${audio.paused?'▶':'Ⅱ'}</button><button id="npNext" aria-label="Next track">▶|</button><button id="npRepeat" class="icon-btn ${state.repeat?'liked':''}" aria-label="Repeat">${state.repeat===2?'↻¹':'↻'}</button></div><div class="now-actions"><button>◷<span>Sleep timer</span></button><button>☷<span>Lyrics</span></button><button data-page="library">＋<span>Add to playlist</span></button></div></div>`;
    updateNowPlaying();
  }
  function updateNowPlaying(){const seek=$('#nowSeek');if(!seek)return;seek.value=String(audio.duration?audio.currentTime/audio.duration*100:0);$('#nowElapsed').textContent=formatTime(audio.currentTime);$('#nowDuration').textContent=formatTime(audio.duration||state.active?.durationSeconds);$('#npPlay').textContent=audio.paused?'▶':'Ⅱ';$('#npVisualizer')?.classList.toggle('playing',!audio.paused);}
  function renderPage() {
    document.body.classList.toggle('radio-mode',state.page==='radio');
    document.body.classList.toggle('now-playing-mode',state.page==='nowplaying');
    if(state.page!=='nowplaying')document.body.style.removeProperty('--now-artwork');
    document.body.dataset.theme=state.theme.toLowerCase();document.body.dataset.visual=state.visualTheme.toLowerCase();if(state.accentColor)document.body.style.setProperty('--lime',state.accentColor);else document.body.style.removeProperty('--lime');document.body.classList.toggle('minimal-mode',state.experience==='MINIMAL');document.body.classList.toggle('no-transitions',state.settings.animateTransitions===false);
    switch(state.page){case 'activation':renderActivation();break;case 'search':renderSearch();break;case 'library':renderLibrary();break;case 'radio':renderRadio();break;case 'replay':renderReplay();break;case 'settings':renderSettings();break;case 'nowplaying':renderNowPlaying();break;default:state.page='home';renderHome();}
    document.querySelectorAll('[data-page]').forEach(button=>button.classList.toggle('active',button.dataset.page===state.page));
  }
  let renderedPlayerTrackKey='';
  function updatePlayer() {
    const track=state.active;
    if(!track)return;
    player.hidden=false;
    const artwork=art(track)||'icons/azmusic-waveform-v6.svg';
    const trackKey=String(track.id||'')+'|'+artwork;
    if(trackKey!==renderedPlayerTrackKey){
      renderedPlayerTrackKey=trackKey;
      $('#playerArt').src=artwork;
      $('#playerTitle').textContent=track.name;
      $('#playerArtist').textContent=track.artistName;
    }
    const playButton=$('#playBtn');
    const playing=audio.paused?'▶':'Ⅱ';
    if(playButton.textContent!==playing)playButton.textContent=playing;
    const playLabel=audio.paused?'Play':'Pause';
    if(playButton.getAttribute('aria-label')!==playLabel)playButton.setAttribute('aria-label',playLabel);
    const favoriteButton=$('#playerFav');
    const liked=isLiked(track.id);
    const favoriteLabel=liked?'♥':'♡';
    if(favoriteButton.textContent!==favoriteLabel)favoriteButton.textContent=favoriteLabel;
    if(favoriteButton.classList.contains('liked')!==liked)favoriteButton.classList.toggle('liked',liked);
    updatePlayerProgress();
  }
  function updatePlayerProgress() {
    if(!state.active)return;
    if(Number.isFinite(audio.duration)){
      $('#seek').value=String(audio.currentTime/audio.duration*100||0);
      $('#elapsed').textContent=formatTime(audio.currentTime);
      $('#duration').textContent=formatTime(audio.duration);
    }
    if(state.page==='nowplaying')updateNowPlaying();
  }
  function addRecent(track) { state.recent=[track,...state.recent.filter(t=>t.id!==track.id)].slice(0,40); save('recent',state.recent); }
  async function playTrack(track, queue=[track], index=0) {
    if(!track?.audioUrl){toast('This track has no playable stream.');return;}
    if(!await verifyActivation()){setPage('activation');return;}
    state.radio=false;state.queue=queue;state.index=index;state.active=track;audio.volume=Number(state.settings.volume??1);audio.playbackRate=Number(state.settings.playbackSpeed??1);audio.src=track.audioUrl;audio.play().then(()=>{toast(`Playing ${track.name}`);addRecent(track);state.plays[track.id]??={track,count:0};state.plays[track.id].track=track;state.plays[track.id].count++;save('plays',state.plays);updatePlayer();}).catch(()=>toast('Playback could not start. Tap play to try again.'));updatePlayer();
    if('mediaSession' in navigator){navigator.mediaSession.metadata=new MediaMetadata({title:track.name,artist:track.artistName,album:track.albumName||'AZ Music',artwork:art(track)?[{src:art(track),sizes:'512x512'}]:[]});navigator.mediaSession.setActionHandler('play',()=>verifyActivation().then(ok=>{if(ok)audio.play();}));navigator.mediaSession.setActionHandler('pause',()=>audio.pause());navigator.mediaSession.setActionHandler('previoustrack',previous);navigator.mediaSession.setActionHandler('nexttrack',next);}
  }
  function next(fromEnded=false){if(!state.queue.length)return;if(state.repeat===2){audio.currentTime=0;audio.play().catch(()=>{});return;}let idx;if(state.shuffle)idx=Math.floor(Math.random()*state.queue.length);else if(state.index+1<state.queue.length)idx=state.index+1;else if(state.repeat===1)idx=0;else return;playTrack(state.queue[idx],state.queue,idx);}
  function previous(){if(audio.currentTime>3){audio.currentTime=0;return;}if(!state.queue.length)return;const idx=(state.index-1+state.queue.length)%state.queue.length;playTrack(state.queue[idx],state.queue,idx);}
  function playRadio(station){state.radio=true;state.active={id:station.id,name:station.name,artistName:station.details,albumArtUrl:'icons/azmusic-waveform-v6.svg'};state.queue=[state.active];state.index=0;audio.src=station.stream;audio.play().then(()=>toast(`Now playing ${station.name}`)).catch(()=>toast('This station stream is not available right now.'));updatePlayer();if('mediaSession' in navigator)navigator.mediaSession.metadata=new MediaMetadata({title:station.name,artist:station.details,album:'AZ Music Radio',artwork:[{src:new URL('icons/azmusic-waveform-v6.svg',location.href).href}]});}
  function toggleLike(track) { if(isLiked(track.id))state.favorites=state.favorites.filter(t=>t.id!==track.id);else state.favorites.unshift(track);save('favorites',state.favorites);renderPage();updatePlayer();toast(isLiked(track.id)?'Added to favorites':'Removed from favorites'); }
  function startSelected(button){const track=JSON.parse(button.dataset.track);toast(`Loading ${track.name}…`);const cards=[...button.closest('.music-grid,.track-list,.quick-grid').querySelectorAll('.music-card[data-track],.track-row[data-track],.quick-card[data-track]')];const queue=cards.map(b=>JSON.parse(b.dataset.track));playTrack(track,queue,Number(button.dataset.play??button.dataset.playQuick??0));}
  document.addEventListener('click',event=>{
    const nav=event.target.closest('[data-page]');if(nav){nav.closest('details.experience-switch')?.removeAttribute('open');setPage(nav.dataset.page);return;}
    const goto=event.target.closest('[data-goto]');if(goto){setPage(goto.dataset.goto);return;}
    const like=event.target.closest('[data-like]');if(like){const data=like.closest('.music-card,.track-row')?.querySelector('[data-track]')?.dataset.track||like.closest('[data-track]')?.dataset.track;const track=data?JSON.parse(data):([...state.favorites,...state.recent].find(t=>t.id===like.dataset.like)||state.plays[like.dataset.like]?.track);if(track)toggleLike(track);return;}
    const add=event.target.closest('[data-add]');if(add){const card=add.closest('.music-card,.track-row');const track=JSON.parse((card.querySelector('[data-track]')||card).dataset.track);if(!state.playlists.length){const name=prompt('Create a playlist for this song:');if(name?.trim()){state.playlists.push({name:name.trim(),tracks:[track]});save('playlists',state.playlists);toast(`Added to ${name.trim()}`);}return;}const options=state.playlists.map((list,i)=>`${i+1}. ${list.name}`).join('\n');const choice=Number(prompt(`Add to which playlist? Enter its number.\n${options}`));const list=state.playlists[choice-1];if(list){if(!list.tracks.some(t=>t.id===track.id))list.tracks.push(track);save('playlists',state.playlists);toast(`Added to ${list.name}`);}return;}
    const play=event.target.closest('[data-play]');if(play){startSelected(play);return;}
    const quick=event.target.closest('[data-play-quick]');if(quick){startSelected(quick);return;}
    if(event.target.closest('#playerTrack')){setPage('nowplaying');return;}
    if(event.target.closest('#collapseNow')){setPage('home');return;}
    if(event.target.closest('#npPlay')){if(audio.paused){if(!state.radio)verifyActivation().then(ok=>{if(ok)audio.play().catch(()=>{});else setPage('activation');});else audio.play().catch(()=>{});}else audio.pause();return;}
    if(event.target.closest('#npNext')){next();return;}
    if(event.target.closest('#npPrev')){previous();return;}
    if(event.target.closest('#npFavorite')){if(state.active)toggleLike(state.active);return;}
    if(event.target.closest('#npShuffle')){state.shuffle=!state.shuffle;$('#npShuffle').classList.toggle('liked',state.shuffle);state.settings.shuffle=state.shuffle;save('settings',state.settings);return;}
    if(event.target.closest('#npRepeat')){state.repeat=(state.repeat+1)%3;$('#npRepeat').classList.toggle('liked',state.repeat>0);$('#npRepeat').textContent=state.repeat===2?'↻¹':'↻';state.settings.repeat=state.repeat;save('settings',state.settings);return;}
    const activationTab=event.target.closest('[data-activation-tab]');if(activationTab){state.activationTab=activationTab.dataset.activationTab;renderActivation();return;}
    if(event.target.id==='checkActivation'){state.activationBusy=true;renderActivation('Checking activation status…');verifyActivation(true).then(ok=>{state.activationBusy=false;if(ok)setPage('home');else if(state.page==='activation')renderActivation('Still awaiting approval or unable to verify.');});return;}
    if(event.target.id==='logoutActivation'){audio.pause();state.activation={email:'',status:'NOT_ACTIVATED'};state.activationVerifiedAt=0;save('activation',state.activation);setPage('activation');return;}
    const radio=event.target.closest('[data-radio]');if(radio){playRadio(stations[Number(radio.dataset.radio)]);return;}
    const radioFilter=event.target.closest('[data-radio-filter]');if(radioFilter){document.querySelectorAll('[data-radio-filter]').forEach(b=>b.classList.toggle('active',b===radioFilter));document.querySelectorAll('.station-card').forEach(card=>{card.hidden=radioFilter.dataset.radioFilter!=='All'&&card.dataset.language!==radioFilter.dataset.radioFilter;});return;}
    const genre=event.target.closest('.genre-chip');if(genre){document.querySelectorAll('.genre-chip').forEach(b=>b.classList.toggle('selected',b===genre));const query=genre.dataset.language==='All'?'Tamil hits':`${genre.dataset.language} hits`;$('#quickPicks').innerHTML='<p class="loading"><span class="inline-spinner" aria-hidden="true"></span> Loading music…</p>';$('#starterTracks').innerHTML='';fetchJson('search/songs',{query,page:0,limit:10}).then(json=>{if(state.page!=='home')return;const tracks=(json.data?.results||[]).map(normalize).filter(t=>t.audioUrl);const quick=$('#quickPicks'),starter=$('#starterTracks');if(quick)quick.innerHTML=tracks.slice(0,6).map((track,i)=>`<button class="quick-card" data-track='${escapeHtml(JSON.stringify(track))}' data-play-quick="${i}"><img src="${escapeHtml(art(track))}" alt=""><span>${escapeHtml(track.name)}</span></button>`).join('');if(starter)starter.innerHTML=renderTracks(tracks.slice(0,10),'popular songs','carousel');}).catch(error=>{if(state.page==='home')$('#quickPicks').innerHTML=`<p class="loading error-text">${escapeHtml(error.message)} <button class="text-btn" data-page="search">Search songs</button></p>`;toast(error.message);});return;}
    const tab=event.target.closest('[data-library-tab]');if(tab){renderLibrary(tab.dataset.libraryTab);return;}
    if(event.target.id==='createPlaylist'){const name=prompt('Name your playlist');if(name?.trim()){state.playlists.push({name:name.trim(),tracks:[]});save('playlists',state.playlists);renderLibrary('Playlists');}return;}
    const playlist=event.target.closest('[data-playlist]');if(playlist){const item=state.playlists[Number(playlist.dataset.playlist)];if(!item)return;page.innerHTML=`${header(escapeHtml(item.name),`${item.tracks.length} songs`)}<div class="tabs"><button class="tab-btn" id="backLibrary">← Your Library</button></div>${renderTracks(item.tracks,'playlist songs')}<button class="text-btn" id="deletePlaylist" data-index="${playlist.dataset.playlist}">Delete playlist</button>`;$('#backLibrary').onclick=()=>renderLibrary('Playlists');$('#deletePlaylist').onclick=()=>{state.playlists.splice(Number(playlist.dataset.playlist),1);save('playlists',state.playlists);renderLibrary('Playlists');};return;}
    if(event.target.id==='shareReplay'){const url=location.href;if(navigator.share)navigator.share({title:'My AZ Music Replay',text:'My listening story with AZ Music',url}).catch(()=>{});else navigator.clipboard?.writeText(url).then(()=>toast('Replay link copied'));return;}
    if(event.target.id==='saveApi'){const value=$('#apiInput').value.trim();try{const url=new URL(value);if(!['https:','http:'].includes(url.protocol))throw new Error();state.api=url.href.endsWith('/')?url.href:`${url.href}/`;localStorage.setItem('azmusic.api',state.api);toast('Music service address saved');setPage('home');}catch{toast('Enter a valid HTTP or HTTPS address');}return;}
    if(event.target.id==='openReplay'){setPage('replay');return;}
    if(event.target.id==='exportBackup'){exportBackup();return;}
    if(event.target.id==='importBackup'){$('#backupFile').click();return;}
    if(event.target.id==='clearStats'){if(confirm('Clear listening history and Replay totals? Favorites and playlists will stay.')){state.recent=[];state.plays={};state.listenMs=0;save('recent',state.recent);save('plays',state.plays);save('listenMs',state.listenMs);renderSettings();toast('Listening history cleared');}return;}
    if(event.target.id==='updatePwa'){navigator.serviceWorker?.getRegistration().then(registration=>registration?.update()).catch(()=>{});toast('Update check started. Reopen AZ Music to load the latest files.');return;}
    if(event.target.id==='reinstallHint'){alert('To refresh the home-screen app icon: remove the installed AZ Music shortcut, open the PWA in your browser, then use the browser menu to install it again. Your browser music data stays on this device.');return;}
  });
  let nowPlayingTouchStart=null;
  document.addEventListener('touchstart',event=>{
    const target=event.target;
    if(state.page!=='nowplaying'||event.touches.length!==1||target.closest('button,input,select,textarea'))return;
    nowPlayingTouchStart={x:event.touches[0].clientX,y:event.touches[0].clientY};
  },{passive:true});
  document.addEventListener('touchend',event=>{
    if(state.page!=='nowplaying'||!nowPlayingTouchStart)return;
    const touch=event.changedTouches[0],deltaY=touch.clientY-nowPlayingTouchStart.y,deltaX=touch.clientX-nowPlayingTouchStart.x;
    if(deltaY>65&&Math.abs(deltaY)>Math.abs(deltaX)*1.25)setPage('home');
    nowPlayingTouchStart=null;
  },{passive:true});
  document.addEventListener('touchcancel',()=>{nowPlayingTouchStart=null;},{passive:true});
  document.addEventListener('keydown',event=>{if((event.key==='Enter'||event.key===' ')&&event.target.matches('.track-row,.music-card')){event.preventDefault();event.target.click();}});
  document.addEventListener('submit',async event=>{if(event.target.id!=='activationForm')return;event.preventDefault();const email=$('#activationEmail').value.trim().toLowerCase();state.activationBusy=true;renderActivation('Checking access…');try{let record;if(state.activationTab==='register')record=await activationRequest('activation/request',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({email,deviceId:installationId})});else{const url=new URL('activation/status',ACTIVATION_API);url.searchParams.set('email',email);url.searchParams.set('deviceId',installationId);record=await activationRequest(url);if(record.status==='NOT_ACTIVATED'){state.activation={email:'',status:'NOT_ACTIVATED'};save('activation',state.activation);throw new Error('This email is not registered. Use Register to request access.');}}if(record.status==='ACTIVE')setPage('home');else renderActivation();}catch(error){renderActivation(error.message||'Could not contact activation service.');}finally{state.activationBusy=false;if(state.page==='activation'){const button=$('#activationForm button[type=submit]');if(button){button.disabled=false;button.textContent=state.activationTab==='login'?'Check access':'Request activation';}$('#page .inline-spinner')?.remove();}}});
  document.addEventListener('change',async event=>{
    const target=event.target;
    if(target.id==='experienceMode'){state.experience=target.value;save('experience',state.experience);renderPage();return;}
    if(target.id==='themeMode'){state.theme=target.value;save('theme',state.theme);renderPage();return;}
    if(target.id==='visualThemeMode'){state.visualTheme=target.value;save('visualTheme',state.visualTheme);renderPage();return;}
    if(target.id==='accentColor'){state.accentColor=target.value;save('accentColor',state.accentColor);document.body.style.setProperty('--lime',state.accentColor);return;}
    if(target.id==='shuffleMode'){state.shuffle=target.checked;state.settings.shuffle=state.shuffle;save('settings',state.settings);return;}
    if(target.id==='repeatMode'){state.repeat=Number(target.value);state.settings.repeat=state.repeat;save('settings',state.settings);return;}
    if(target.id==='playbackSpeed'){state.settings.playbackSpeed=Number(target.value);audio.playbackRate=state.settings.playbackSpeed;save('settings',state.settings);return;}
    if(target.id==='backupFile'){await importBackup(target.files?.[0]);target.value='';return;}
    if(target.matches('[data-setting]')){const key=target.dataset.setting;state.settings[key]=target.type==='checkbox'?target.checked:(key==='volume'?Number(target.value)/100:Number(target.value));save('settings',state.settings);if(key==='volume')audio.volume=state.settings.volume;if(key==='visualizer'&&state.page==='nowplaying')renderNowPlaying();if(key==='animateTransitions')document.body.classList.toggle('no-transitions',!target.checked);return;}
  });
  $('#playBtn').addEventListener('click',async()=>{if(audio.paused){if(!state.radio&&!await verifyActivation()){setPage('activation');return;}audio.play().catch(()=>toast('Playback could not start.'));}else audio.pause();});
  $('#nextBtn').addEventListener('click',next);$('#prevBtn').addEventListener('click',previous);
  $('#playerFav').addEventListener('click',()=>{if(state.active&&!state.radio)toggleLike(state.active);});
  $('#seek').addEventListener('input',event=>{if(Number.isFinite(audio.duration))audio.currentTime=audio.duration*Number(event.target.value)/100;});
  document.addEventListener('input',event=>{if(event.target.id==='nowSeek'&&Number.isFinite(audio.duration))audio.currentTime=audio.duration*Number(event.target.value)/100;if(event.target.dataset.setting==='volume'){const value=Number(event.target.value);audio.volume=value/100;state.settings.volume=value;save('settings',state.settings);$('#volumeValue').textContent=`${value}%`;}});
  audio.addEventListener('timeupdate',updatePlayerProgress);audio.addEventListener('loadedmetadata',updatePlayerProgress);audio.addEventListener('play',updatePlayer);audio.addEventListener('pause',updatePlayer);audio.addEventListener('ended',()=>{if(state.radio||state.settings.autoPlayNext===false)return;next(true);});
  let listenStarted=0;
  function flushListening(){if(listenStarted){state.listenMs+=Date.now()-listenStarted;listenStarted=0;save('listenMs',state.listenMs);}}
  audio.addEventListener('play',()=>{if(!state.radio&&!listenStarted)listenStarted=Date.now();});
  audio.addEventListener('pause',flushListening);
  audio.addEventListener('ended',flushListening);
  window.addEventListener('pagehide',flushListening);
  setInterval(()=>{if(listenStarted){state.listenMs+=Date.now()-listenStarted;listenStarted=Date.now();save('listenMs',state.listenMs);}},15000);
  const installButton=$('#installBtn');let installPrompt;
  window.addEventListener('beforeinstallprompt',event=>{event.preventDefault();installPrompt=event;installButton.hidden=false;});
  installButton.addEventListener('click',async()=>{if(!installPrompt)return;installPrompt.prompt();await installPrompt.userChoice;installPrompt=null;installButton.hidden=true;});
  window.addEventListener('hashchange',()=>{const route=location.hash.slice(1);if(route&&route!==state.page){state.page=route;renderPage();}});
  if('serviceWorker' in navigator)window.addEventListener('load',()=>navigator.serviceWorker.register('./sw.js',{updateViaCache:'none'}).then(registration=>registration.update()).catch(()=>{}));
  if(!state.activation.email&&state.page!=='radio')state.page='activation';
  renderPage();
  if(state.activation.email&&state.page!=='radio')verifyActivation(true).then(ok=>{if(!ok)setPage('activation');});
})();
