(() => {
  const DEFAULT_API = 'https://jiosaavn-api.azeemzahira111.workers.dev/api/';
  const stations = [
    ['Shakthi FM','Tamil Â· 103.9 / 104.1 FM','https://mbc.thestreamtech.com:8086/stream'],
    ['Sooriyan FM','Tamil Â· 103.4 / 103.6 FM','https://radio.lotustechnologieslk.net:8006/'],
    ['Vasantham FM','Tamil Â· 102.6 / 102.8 FM','https://cp12.serverse.com/proxy/vasanthamfm?mp=/stream'],
    ['SLBC Tamil National','Tamil Â· 102.1 / 102.3 FM','https://stream-32.zeno.fm/xekhrn4zetzuv'],
    ['Hiru FM','Sinhala Â· 96.1 / 96.3 FM','https://radio.lotustechnologieslk.net:2020/stream/hirufmgarden/stream/1/'],
    ['Shaa FM','Sinhala Â· 90.9 / 91.1 FM','https://radio.lotustechnologieslk.net:2020/stream/shaafmgarden'],
    ['Neth FM','Sinhala Â· 94.8 / 95.0 FM','https://cp11.serverse.com/proxy/nethfm/stream'],
    ['Gold FM','English Â· 93.0 / 93.2 FM','https://radio.lotustechnologieslk.net:2020/stream/goldfmgarden'],
    ['Sun FM','English Â· 98.7 / 98.9 FM','https://radio.lotustechnologieslk.net:2020/stream/sunfmgarden']
  ].map(([name, details, stream], i) => ({ id:`radio-${i}`, name, details, stream }));

  const read = (key, fallback) => { try { return JSON.parse(localStorage.getItem(`azmusic.${key}`)) ?? fallback; } catch { return fallback; } };
  const save = (key, value) => localStorage.setItem(`azmusic.${key}`, JSON.stringify(value));
  const state = {
    page: location.hash.slice(1) || 'home',
    api: localStorage.getItem('azmusic.api') || DEFAULT_API,
    favorites: read('favorites', []), recent: read('recent', []), playlists: read('playlists', []),
    plays: read('plays', {}), listenMs: read('listenMs', 0), queue: [], index: -1, active: null, radio: false,
    searchTimer: 0, searchSeq: 0
  };
  const $ = s => document.querySelector(s);
  const page = $('#page'), audio = $('#audio'), player = $('#player');
  const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, char => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[char]));
  const formatTime = seconds => { if (!Number.isFinite(seconds)) return '0:00'; const n=Math.max(0,Math.floor(seconds)); return `${Math.floor(n/60)}:${String(n%60).padStart(2,'0')}`; };
  const art = track => track?.albumArtUrl || track?.image || '';
  const isLiked = id => state.favorites.some(t => t.id === id);
  const toast = message => { const node=$('#toast'); node.textContent=message; node.classList.add('show'); clearTimeout(toast.timer); toast.timer=setTimeout(()=>node.classList.remove('show'),2200); };
  const apiUrl = (path, params={}) => { const url=new URL(path, state.api.endsWith('/') ? state.api : `${state.api}/`); Object.entries(params).forEach(([k,v])=>url.searchParams.set(k,v)); return url; };
  async function fetchJson(path, params) {
    const response = await fetch(apiUrl(path, params), { headers: { accept:'application/json' } });
    if (!response.ok) throw new Error(`Music service returned ${response.status}`);
    return response.json();
  }
  function normalize(song) {
    const images=song.image || [];
    const downloads=song.downloadUrl || [];
    const primary=song.artists?.primary || song.artists?.all || [];
    const bestImage=images.find(x=>/500|high/i.test(x.quality||'')) || images.at(-1) || images[0];
    const stream=downloads.find(x=>/320|high/i.test(x.quality||'')) || downloads.at(-1) || downloads[0];
    return { id:String(song.id), name:song.name||'Unknown song', artistName:primary.map(a=>a.name).filter(Boolean).join(', ')||'Unknown artist', albumName:song.album?.name||'', albumArtUrl:bestImage?.url||bestImage?.link||'', audioUrl:stream?.url||stream?.link||'', durationSeconds:Number(song.duration)||0, language:song.language||'' };
  }
  function trackCard(track, index) {
    const safe=escapeHtml(JSON.stringify(track).replace(/</g,'\\u003c'));
    return `<article class="music-card"><img class="cover" loading="lazy" src="${escapeHtml(art(track))}" alt="${escapeHtml(track.name)} cover" onerror="this.style.visibility='hidden'"><div class="music-meta"><strong title="${escapeHtml(track.name)}">${escapeHtml(track.name)}</strong><small title="${escapeHtml(track.artistName)}">${escapeHtml(track.artistName)}</small><div class="track-actions"><button class="icon-btn ${isLiked(track.id)?'liked':''}" data-like="${escapeHtml(track.id)}" aria-label="${isLiked(track.id)?'Remove from':'Add to'} favorites">${isLiked(track.id)?'â™¥':'â™¡'}</button><button class="icon-btn" data-add="${escapeHtml(track.id)}" aria-label="Add to playlist">ï¼‹</button><button class="play-card" data-play="${index}" data-track='${safe}' aria-label="Play ${escapeHtml(track.name)}">â–¶</button></div></div></article>`;
  }
  function renderTracks(tracks, title='Tracks') {
    if (!tracks?.length) return `<div class="empty-state"><strong>No ${escapeHtml(title.toLowerCase())} yet</strong>Play a song or search the catalog to get started.</div>`;
    return `<div class="music-grid">${tracks.map(trackCard).join('')}</div>`;
  }
  function setPage(name) {
    state.page=name; location.hash=name;
    document.querySelectorAll('[data-page]').forEach(button=>button.classList.toggle('active',button.dataset.page===name));
    renderPage();
  }
  function header(title, subtitle='') { return `<h1 class="page-title">${title}</h1>${subtitle?`<p class="subhead">${subtitle}</p>`:''}`; }
  function section(title, subtitle='', action='') { return `<div class="section-head"><div><h2>${title}</h2>${subtitle?`<p>${subtitle}</p>`:''}</div>${action}</div>`; }

  async function renderHome() {
    page.innerHTML=`<div class="hero"><div class="hero-copy"><div class="eyebrow">Your sound. Your story.</div><h1>Music that<br>moves with you.</h1><p>Find your next favorite, tune in live, and revisit the songs that made your year.</p><button class="pill-cta" data-goto="search">Explore music&nbsp; â†’</button></div></div>
      ${section('Pick up where you left off','Your recent plays')}${state.recent.length?renderTracks(state.recent.slice(0,5)):`<div class="empty-state"><strong>Your listening starts here</strong>Search for a song and press play.</div>`}
      ${section('Tune in live','Sri Lankan radio stations','<button class="text-btn" data-goto="radio">All stations â†’</button>')}<div class="quick-grid">${stations.slice(0,4).map((s,i)=>`<button class="quick-card" data-radio="${i}"><div class="station-emblem">â—‰</div><strong>${escapeHtml(s.name)}</strong><small>${escapeHtml(s.details)}</small></button>`).join('')}</div>
      <div class="footer-note">Music catalog and streaming are provided by the configured JioSaavn API service. This PWA stores your favorites, playlists, and listening recap in this browser.</div>`;
    const seq=++state.searchSeq;
    try { const json=await fetchJson('search/songs',{query:'Tamil hits 2026',page:0,limit:10}); if(seq!==state.searchSeq||state.page!=='home')return; const tracks=(json.data?.results||[]).map(normalize).filter(t=>t.audioUrl); const anchor=[...page.querySelectorAll('.section-head h2')].find(x=>x.textContent==='Tune in live')?.parentElement?.parentElement; if(anchor)anchor.insertAdjacentHTML('beforebegin',`${section('Made for your mood','Popular picks right now')}${renderTracks(tracks)}`); }
    catch { if(state.page==='home') page.insertAdjacentHTML('beforeend','<p class="footer-note">Catalog preview is unavailable right now. Search again when youâ€™re back online.</p>'); }
  }
  function renderSearch() {
    page.innerHTML=`${header('Search','Explore songs from the AZ Music catalog.')}<label class="searchbar"><span>âŒ•</span><input id="searchInput" type="search" placeholder="Songs, artists, albumsâ€¦" autocomplete="off" aria-label="Search songs"></label><div id="searchResults"><div class="empty-state"><strong>What do you want to hear?</strong>Search by song title or artist name.</div></div>`;
    $('#searchInput').addEventListener('input', event=>{ clearTimeout(state.searchTimer); const query=event.target.value.trim(); if(query.length<2){$('#searchResults').innerHTML='<div class="empty-state"><strong>What do you want to hear?</strong>Enter at least two characters.</div>';return;} $('#searchResults').innerHTML='<p class="loading">Finding your musicâ€¦</p>'; state.searchTimer=setTimeout(()=>searchTracks(query),280); });
    $('#searchInput').focus({preventScroll:true});
  }
  async function searchTracks(query) {
    const seq=++state.searchSeq;
    try { const json=await fetchJson('search/songs',{query,page:0,limit:30}); if(seq!==state.searchSeq||state.page!=='search')return; const tracks=(json.data?.results||[]).map(normalize).filter(t=>t.audioUrl); $('#searchResults').innerHTML=tracks.length?`${section(`${tracks.length} results`,escapeHtml(query))}${renderTracks(tracks)}`:'<div class="empty-state"><strong>No matches found</strong>Try another title or artist.</div>'; }
    catch(error){ if(seq===state.searchSeq)$('#searchResults').innerHTML=`<div class="empty-state error-text"><strong>Couldnâ€™t search right now</strong>${escapeHtml(error.message)}. Check your connection or API address in settings.</div>`; }
  }
  function renderLibrary(tab='Favorites') {
    const tabs=['Favorites','Recently Played','Playlists'];
    const content=tab==='Favorites'?renderTracks(state.favorites,'favorites'):tab==='Recently Played'?renderTracks(state.recent,'recent plays'):`<div class="section-head"><div><h2>Your playlists</h2><p>Saved on this device</p></div><button class="primary-btn" id="createPlaylist">ï¼‹ New playlist</button></div>${state.playlists.length?state.playlists.map((list,i)=>`<button class="history-row playlist-row" data-playlist="${i}"><span class="station-emblem">â™«</span><div><strong>${escapeHtml(list.name)}</strong><small>${list.tracks.length} songs</small></div><span>â€º</span></button>`).join(''):'<div class="empty-state"><strong>No playlists yet</strong>Create one and save your favorite songs.</div>'}`;
    page.innerHTML=`${header('Your Library','Your collections and recent listening.') }<div class="tabs">${tabs.map(name=>`<button class="tab-btn ${name===tab?'active':''}" data-library-tab="${name}">${name}</button>`).join('')}</div>${content}`;
  }
  function renderRadio() {
    page.innerHTML=`${header('Radio','Tap a station to start listening live.')}<div class="tabs"><button class="tab-btn active">Sri Lanka</button><button class="tab-btn">Tamil</button><button class="tab-btn">Sinhala</button><button class="tab-btn">English</button></div><div class="station-grid">${stations.map((s,i)=>`<article class="station-card"><div class="station-emblem">â—‰</div><strong>${escapeHtml(s.name)}</strong><small>${escapeHtml(s.details)}</small><button class="primary-btn" data-radio="${i}">â–¶ Listen live</button></article>`).join('')}</div><p class="footer-note">Live streams are supplied by their station providers. Stream availability may vary by region and network.</p>`;
  }
  function renderReplay() {
    const plays=Object.values(state.plays).sort((a,b)=>b.count-a.count);
    const topSong=plays[0]?.track;
    const artists={}; plays.forEach(p=>{const name=p.track.artistName||'Unknown artist';artists[name]=(artists[name]||0)+p.count;});
    const topArtist=Object.entries(artists).sort((a,b)=>b[1]-a[1])[0];
    const hours=(state.listenMs/3600000);
    const minutes=Math.floor(state.listenMs/60000);
    page.innerHTML=`<div class="replay-hero"><div class="eyebrow">AZ MUSIC Â· YOUR LISTENING STORY</div><h1>Your Replay</h1><p>Your favorite tracks, artists, and listening minutes come together in a shareable poster-inspired recap. Your stats stay on this device.</p><button class="pill-cta" id="shareReplay">Share your Replay&nbsp; â†—</button></div>
      <div class="replay-grid">
        <article class="replay-card"><div class="replay-number">01 Â· YOUR TIME</div><div class="replay-value">${minutes.toLocaleString()}<small style="font-size:15px"> min</small></div><div class="replay-label">spent listening in this browser</div></article>
        <article class="replay-card"><div class="replay-number">02 Â· TOP ARTIST</div><div class="replay-value" style="font-size:clamp(22px,3vw,34px)">${escapeHtml(topArtist?.[0]||'â€”')}</div><div class="replay-label">${topArtist?`${topArtist[1]} plays`:'Your story is just starting'}</div></article>
        <article class="replay-card replay-wide"><div class="replay-number">03 Â· ON REPEAT</div><div class="replay-artist">${topSong?`<img class="artist-avatar" src="${escapeHtml(art(topSong))}" alt="" onerror="this.style.visibility='hidden'">`:''}<div><div class="replay-value" style="font-size:clamp(23px,3.2vw,38px)">${escapeHtml(topSong?.name||'Your next favorite')}</div><div class="replay-label">${escapeHtml(topSong?.artistName||'Play a song to add it to Replay')}</div></div></div></article>
        <article class="replay-card"><div class="replay-number">04 Â· TOTAL PLAYS</div><div class="replay-value">${Object.values(state.plays).reduce((sum,p)=>sum+p.count,0)}</div><div class="replay-label">songs played</div></article>
        <article class="replay-card"><div class="replay-number">05 Â· TIME ON MUSIC</div><div class="replay-value">${hours.toFixed(hours<10?1:0)}<small style="font-size:15px"> hrs</small></div><div class="replay-label">of music, your way</div></article>
        <article class="replay-card replay-wide" style="min-height:130px;display:flex;align-items:center;gap:18px"><img src="icons/icon.svg" alt="AZ Music" style="width:54px;height:54px"><div><div class="replay-number">AZ MUSIC</div><div class="replay-label" style="font-size:16px;margin-top:9px;color:var(--ink)">Your sound. Your story.</div></div></article>
      </div><p class="footer-note">Replay starts counting when you listen in this browser. It does not import your Android appâ€™s listening history. Use the share button to share this page.</p>`;
  }
  function renderSettings() {
    page.innerHTML=`${header('Settings','Set the music catalog endpoint used by this PWA.')}<div class="settings-card"><strong>Music service</strong><p class="subhead">The PWA uses the same JioSaavn API service as AZ Music. A custom endpoint must allow browser CORS requests.</p><label for="apiInput">JioSaavn API base URL</label><input id="apiInput" value="${escapeHtml(state.api)}" spellcheck="false"><button id="saveApi" class="primary-btn" style="margin-top:15px">Save address</button><p class="footer-note">Your favorites, playlists, and playback recap are stored only in this browser. Use Settings â†’ Clear site data in your browser to delete them.</p></div>`;
  }
  function renderPage() {
    switch(state.page){case 'search':renderSearch();break;case 'library':renderLibrary();break;case 'radio':renderRadio();break;case 'replay':renderReplay();break;case 'settings':renderSettings();break;default:state.page='home';renderHome();}
    document.querySelectorAll('[data-page]').forEach(button=>button.classList.toggle('active',button.dataset.page===state.page));
  }
  function updatePlayer() {
    if(!state.active)return; player.hidden=false; $('#playerArt').src=art(state.active)||'icons/icon.svg'; $('#playerTitle').textContent=state.active.name; $('#playerArtist').textContent=state.active.artistName; $('#playBtn').textContent=audio.paused?'â–¶':'â…¡'; $('#playBtn').setAttribute('aria-label',audio.paused?'Play':'Pause'); $('#playerFav').textContent=isLiked(state.active.id)?'â™¥':'â™¡'; $('#playerFav').classList.toggle('liked',isLiked(state.active.id));
    if(Number.isFinite(audio.duration)){ $('#seek').value=String(audio.currentTime/audio.duration*100||0); $('#elapsed').textContent=formatTime(audio.currentTime); $('#duration').textContent=formatTime(audio.duration); }
  }
  function addRecent(track) { state.recent=[track,...state.recent.filter(t=>t.id!==track.id)].slice(0,40); save('recent',state.recent); }
  function playTrack(track, queue=[track], index=0) {
    if(!track?.audioUrl){toast('This track has no playable stream.');return;}
    state.radio=false;state.queue=queue;state.index=index;state.active=track;audio.src=track.audioUrl;audio.play().then(()=>{add_6òÚ$z{-®éÜj×åtœ¤í¥˜¡Á±…ä¥íÍÑ…ÉÑM•±•Ñ•¡Á±…ä¤íÉ•ÑÕÉ¸íô(€€€½¹ÍĞ±¥­”õ•Ù•¹Ğ¹Ñ…É•Ğ¹±½Í•ÍĞ m‘…Ñ„µ±¥­•tœ¤í¥˜¡±¥­”¥í½¹ÍĞ‘…Ñ„õ±¥­”¹±½Í•ÍĞ œ¹µÕÍ¥Œµ…Éœ¤ü¹ÅÕ•ÉåM•±•Ñ½È m‘…Ñ„µÑÉ…­tœ¤ü¹‘…Ñ…Í•Ğ¹ÑÉ…¬í½¹ÍĞÑÉ…¬õ‘…Ñ„ı)M=8¹Á…ÉÍ”¡‘…Ñ„¤è¡l¸¸¹ÍÑ…Ñ”¹™…Ù½É¥Ñ•Ì°¸¸¹ÍÑ…Ñ”¹É••¹Ñt¹™¥¹¡ĞôùĞ¹¥ôôõ±¥­”¹‘…Ñ…Í•Ğ¹±¥­”¥ññÍÑ…Ñ”¹Á±…åÍm±¥­”¹‘…Ñ…Í•Ğ¹±¥­•tü¹ÑÉ…¬¤í¥˜¡ÑÉ…¬¥Ñ½±•1¥­”¡ÑÉ…¬¤í•±Í”Ñ½…ÍĞ A±…äÑ¡¥ÌÍ½¹œ™¥ÉÍĞÑ¼Í…Ù”¥Ğ¸œ¤íÉ•ÑÕÉ¸íô(€€€½¹ÍĞ…‘õ•Ù•¹Ğ¹Ñ…É•Ğ¹±½Í•ÍĞ m‘…Ñ„µ…‘‘tœ¤í¥˜¡…‘¥í½¹ÍĞ…Éõ…‘¹±½Í•ÍĞ œ¹µÕÍ¥Œµ…Éœ¤í½¹ÍĞÑÉ…¬õ)M=8¹Á…ÉÍ”¡…É¹ÅÕ•ÉåM•±•Ñ½È m‘…Ñ„µÑÉ…­tœ¤¹‘…Ñ…Í•Ğ¹ÑÉ…¬¤í¥˜ …ÍÑ…Ñ”¹Á±…å±¥ÍÑÌ¹±•¹Ñ ¥í½¹ÍĞ¹…µ”õÁÉ½µÁĞ É•…Ñ”„Á±…å±¥ÍĞ™½ÈÑ¡¥ÌÍ½¹œèœ¤í¥˜¡¹…µ”ü¹ÑÉ¥´ ¤¥íÍÑ…Ñ”¹Á±…å±¥ÍÑÌ¹ÁÕÍ ¡í¹…µ”é¹…µ”¹ÑÉ¥´ ¤±ÑÉ…­ÌémÑÉ…­uô¤íÍ…Ù” Á±…å±¥ÍÑÌœ±ÍÑ…Ñ”¹Á±…å±¥ÍÑÌ¤íÑ½…ÍĞ¡‘‘•Ñ¼€‘í¹…µ”¹ÑÉ¥´ ¥õ€¤íõÉ•ÑÕÉ¸íõ½¹ÍĞ½ÁÑ¥½¹ÌõÍÑ…Ñ”¹Á±…å±¥ÍÑÌ¹µ…À ¡±¥ÍĞ±¤¤ôù€‘í¤¬Åô¸€‘í±¥ÍĞ¹¹…µ•õ€¤¹©½¥¸ q¸œ¤í½¹ÍĞ¡½¥”õ9Õµ‰•È¡ÁÉ½µÁĞ¡‘Ñ¼İ¡¥ Á±…å±¥ÍĞü¹Ñ•È¥ÑÌ¹Õµ‰•È¹q¸‘í½ÁÑ¥½¹Íõ€¤¤í½¹ÍĞ±¥ÍĞõÍÑ…Ñ”¹Á±…å±¥ÍÑÍm¡½¥”´Åtí¥˜¡±¥ÍĞ¥í¥˜ …±¥ÍĞ¹ÑÉ…­Ì¹Í½µ”¡ĞôùĞ¹¥ôôõÑÉ…¬¹¥¤¥±¥ÍĞ¹ÑÉ…­Ì¹ÁÕÍ ¡ÑÉ…¬¤íÍ…Ù” Á±…å±¥ÍÑÌœ±ÍÑ…Ñ”¹Á±…å±¥ÍÑÌ¤íÑ½…ÍĞ¡‘‘•Ñ¼€‘í±¥ÍĞ¹¹…µ•õ€¤íõÉ•ÑÕÉ¸íô(€€€½¹ÍĞÉ…‘¥¼õ•Ù•¹Ğ¹Ñ…É•Ğ¹±½Í•ÍĞ m‘…Ñ„µÉ…‘¥½tœ¤í¥˜¡É…‘¥¼¥íÁ±…åI…‘¥¼¡ÍÑ…Ñ¥½¹Ím9Õµ‰•È¡É…‘¥¼¹‘…Ñ…Í•Ğ¹É…‘¥¼¥t¤íÉ•ÑÕÉ¸íô(€€€½¹ÍĞÑ…ˆõ•Ù•¹Ğ¹Ñ…É•Ğ¹±½Í•ÍĞ m‘…Ñ„µ±¥‰É…ÉäµÑ…‰tœ¤í¥˜¡Ñ…ˆ¥íÉ•¹‘•É1¥‰É…Éä¡Ñ…ˆ¹‘…Ñ…Í•Ğ¹±¥‰É…ÉåQ…ˆ¤íÉ•ÑÕÉ¸íô(€€€¥˜¡•Ù•¹Ğ¹Ñ…É•Ğ¹¥ôôôÉ•…Ñ•A±…å±¥ÍĞœ¥í½¹ÍĞ¹…µ”õÁÉ½µÁĞ 9…µ”å½ÕÈÁ±…å±¥ÍĞœ¤í¥˜¡¹…µ”ü¹ÑÉ¥´ ¤¥íÍÑ…Ñ”¹Á±…å±¥ÍÑÌ¹ÁÕÍ ¡í¹…µ”é¹…µ”¹ÑÉ¥´ ¤±ÑÉ…­Ìémuô¤íÍ…Ù” Á±…å±¥ÍÑÌœ±ÍÑ…Ñ”¹Á±…å±¥ÍÑÌ¤íÉ•¹‘•É1¥‰É…Éä A±…å±¥ÍÑÌœ¤íõÉ•ÑÕÉ¸íô(€€€½¹ÍĞÁ±…å±¥ÍĞõ•Ù•¹Ğ¹Ñ…É•Ğ¹±½Í•ÍĞ m‘…Ñ„µÁ±…å±¥ÍÑtœ¤í¥˜¡Á±…å±¥ÍĞ¥í½¹ÍĞ¥Ñ•´õÍÑ…Ñ”¹Á±…å±¥ÍÑÍm9Õµ‰•È¡Á±…å±¥ÍĞ¹‘…Ñ…Í•Ğ¹Á±…å±¥ÍĞ¥tí¥˜ …¥Ñ•´¥É•ÑÕÉ¸íÁ…”¹¥¹¹•É!Q50õ€‘í¡•…‘•È¡•Í…Á•!Ñµ°¡¥Ñ•´¹¹…µ”¤±€‘í¥Ñ•´¹ÑÉ…­Ì¹±•¹Ñ¡ôÍ½¹Í€¥ôñ‘¥Ø±…ÍÌô‰Ñ…‰Ìˆøñ‰ÕÑÑ½¸±…ÍÌô‰Ñ…ˆµ‰Ñ¸ˆ¥ô‰‰…­1¥‰É…ÉäˆûŠ@e½ÕÈ1¥‰É…Éäğ½‰ÕÑÑ½¸øğ½‘¥Øø‘íÉ•¹‘•ÉQÉ…­Ì¡¥Ñ•´¹ÑÉ…­Ì°Á±…å±¥ÍĞÍ½¹Ìœ¥ôñ‰ÕÑÑ½¸±…ÍÌô‰Ñ•áĞµ‰Ñ¸ˆ¥ô‰‘•±•Ñ•A±…å±¥ÍĞˆ‘…Ñ„µ¥¹‘•àôˆ‘íÁ±…å±¥ÍĞ¹‘…Ñ…Í•Ğ¹Á±…å±¥ÍÑôˆù•±•Ñ”Á±…å±¥ÍĞğ½‰ÕÑÑ½¸ù€ì œ‰…­1¥‰É…Éäœ¤¹½¹±¥¬ô ¤ôùÉ•¹‘•É1¥‰É…Éä A±…å±¥ÍÑÌœ¤ì œ‘•±•Ñ•A±…å±¥ÍĞœ¤¹½¹±¥¬ô ¤ôùíÍÑ…Ñ”¹Á±…å±¥ÍÑÌ¹ÍÁ±¥”¡9Õµ‰•È¡Á±…å±¥ÍĞ¹‘…Ñ…Í•Ğ¹Á±…å±¥ÍĞ¤°Ä¤íÍ…Ù” Á±…å±¥ÍÑÌœ±ÍÑ…Ñ”¹Á±…å±¥ÍÑÌ¤íÉ•¹‘•É1¥‰É…Éä A±…å±¥ÍÑÌœ¤íôíÉ•ÑÕÉ¸íô(€€€¥˜¡•Ù•¹Ğ¹Ñ…É•Ğ¹¥ôôôÍ¡…É•I•Á±…äœ¥í½¹ÍĞÕÉ°õ±½…Ñ¥½¸¹¡É•˜í¥˜¡¹…Ù¥…Ñ½È¹Í¡…É”¥¹…Ù¥…Ñ½È¹Í¡…É”¡íÑ¥Ñ±”è5äh5ÕÍ¥ŒI•Á±…äœ±Ñ•áĞè5ä±¥ÍÑ•¹¥¹œÍÑ½Éäİ¥Ñ h5ÕÍ¥Œœ±ÕÉ±ô¤¹…Ñ   ¤ôùíô¤í•±Í”¹…Ù¥…Ñ½È¹±¥Á‰½…Éü¹İÉ¥Ñ•Q•áĞ¡ÕÉ°¤¹Ñ¡•¸  ¤ôùÑ½…ÍĞ I•Á±…ä±¥¹¬½Á¥•œ¤¤íÉ•ÑÕÉ¸íô(€€€¥˜¡•Ù•¹Ğ¹Ñ…É•Ğ¹¥ôôôÍ…Ù•Á¤œ¥í½¹ÍĞÙ…±Õ”ô œ…Á¥%¹ÁÕĞœ¤¹Ù…±Õ”¹ÑÉ¥´ ¤íÑÉåí½¹ÍĞÕÉ°õ¹•ÜUI0¡Ù…±Õ”¤í¥˜ …l¡ÑÑÁÌèœ°¡ÑÑÀèt¹¥¹±Õ‘•Ì¡ÕÉ°¹ÁÉ½Ñ½½°¤¥Ñ¡É½Ü¹•ÜÉÉ½È ¤íÍÑ…Ñ”¹…Á¤õÕÉ°¹¡É•˜¹•¹‘Í]¥Ñ  œ¼œ¤ıÕÉ°¹¡É•˜é€‘íÕÉ°¹¡É•™ô½€í±½…±MÑ½É…”¹Í•Ñ%Ñ•´ …éµÕÍ¥Œ¹…Á¤œ±ÍÑ…Ñ”¹…Á¤¤íÑ½…ÍĞ 5ÕÍ¥ŒÍ•ÉÙ¥”…‘‘É•ÍÌÍ…Ù•œ¤íÍ•ÑA…” ¡½µ”œ¤íõ…Ñ¡íÑ½…ÍĞ ¹Ñ•È„Ù…±¥!QQ@½È!QQAL…‘‘É•ÍÌœ¤íõÉ•ÑÕÉ¸íô(€€€¥˜¡•Ù•¹Ğ¹Ñ…É•Ğ¹¥ôôôÁÉ½™¥±•	Ñ¸œ¥íÍ•ÑA…” Í•ÑÑ¥¹Ìœ¤íÉ•ÑÕÉ¸íô(€ô¤ì(€€ œÁ±…å	Ñ¸œ¤¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È ±¥¬œ° ¤ôùí¥˜¡…Õ‘¥¼¹Á…ÕÍ•¥…Õ‘¥¼¹Á±…ä ¤¹…Ñ   ¤ôùÑ½…ÍĞ A±…å‰…¬½Õ±¹½ĞÍÑ…ÉĞ¸œ¤¤í•±Í”…Õ‘¥¼¹Á…ÕÍ” ¤íô¤ì(€€ œ¹•áÑ	Ñ¸œ¤¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È ±¥¬œ±¹•áĞ¤ì œÁÉ•Ù	Ñ¸œ¤¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È ±¥¬œ±ÁÉ•Ù¥½ÕÌ¤ì(€€ œÁ±…å•É…Øœ¤¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È ±¥¬œ° ¤ôùí¥˜¡ÍÑ…Ñ”¹…Ñ¥Ù”˜˜…ÍÑ…Ñ”¹É…‘¥¼¥Ñ½±•1¥­”¡ÍÑ…Ñ”¹…Ñ¥Ù”¤íô¤ì(€€ œÍ••¬œ¤¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È ¥¹ÁÕĞœ±•Ù•¹Ğôùí¥˜¡9Õµ‰•È¹¥Í¥¹¥Ñ”¡…Õ‘¥¼¹‘ÕÉ…Ñ¥½¸¤¥…Õ‘¥¼¹ÕÉÉ•¹ÑQ¥µ”õ…Õ‘¥¼¹‘ÕÉ…Ñ¥½¸©9Õµ‰•È¡•Ù•¹Ğ¹Ñ…É•Ğ¹Ù…±Õ”¤¼ÄÀÀíô¤ì(€…Õ‘¥¼¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È Ñ¥µ•ÕÁ‘…Ñ”œ±ÕÁ‘…Ñ•A±…å•È¤í…Õ‘¥¼¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È ±½…‘•‘µ•Ñ…‘…Ñ„œ±ÕÁ‘…Ñ•A±…å•È¤í…Õ‘¥¼¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È Á±…äœ±ÕÁ‘…Ñ•A±…å•È¤í…Õ‘¥¼¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È Á…ÕÍ”œ±ÕÁ‘…Ñ•A±…å•È¤í…Õ‘¥¼¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È •¹‘•œ±¹•áĞ¤ì(€±•Ğ±¥ÍÑ•¹MÑ…ÉÑ•ôÀì(€™Õ¹Ñ¥½¸™±ÕÍ¡1¥ÍÑ•¹¥¹œ ¥í¥˜¡±¥ÍÑ•¹MÑ…ÉÑ•¥íÍÑ…Ñ”¹±¥ÍÑ•¹5Ì¬õ…Ñ”¹¹½Ü ¤µ±¥ÍÑ•¹MÑ…ÉÑ•í±¥ÍÑ•¹MÑ…ÉÑ•ôÀíÍ…Ù” ±¥ÍÑ•¹5Ìœ±ÍÑ…Ñ”¹±¥ÍÑ•¹5Ì¤íõô(€…Õ‘¥¼¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È Á±…äœ° ¤ôùí¥˜ …ÍÑ…Ñ”¹É…‘¥¼˜˜…±¥ÍÑ•¹MÑ…ÉÑ•¥±¥ÍÑ•¹MÑ…ÉÑ•õ…Ñ”¹¹½Ü ¤íô¤ì(€…Õ‘¥¼¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È Á…ÕÍ”œ±™±ÕÍ¡1¥ÍÑ•¹¥¹œ¤ì(€…Õ‘¥¼¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È •¹‘•œ±™±ÕÍ¡1¥ÍÑ•¹¥¹œ¤ì(€İ¥¹‘½Ü¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È Á…•¡¥‘”œ±™±ÕÍ¡1¥ÍÑ•¹¥¹œ¤ì(€Í•Ñ%¹Ñ•ÉÙ…°  ¤ôùí¥˜¡±¥ÍÑ•¹MÑ…ÉÑ•¥íÍÑ…Ñ”¹±¥ÍÑ•¹5Ì¬õ…Ñ”¹¹½Ü ¤µ±¥ÍÑ•¹MÑ…ÉÑ•í±¥ÍÑ•¹MÑ…ÉÑ•õ…Ñ”¹¹½Ü ¤íÍ…Ù” ±¥ÍÑ•¹5Ìœ±ÍÑ…Ñ”¹±¥ÍÑ•¹5Ì¤íõô°ÄÔÀÀÀ¤ì(€½¹ÍĞ¥¹ÍÑ…±±	ÕÑÑ½¸ô œ¥¹ÍÑ…±±	Ñ¸œ¤í±•Ğ¥¹ÍÑ…±±AÉ½µÁĞì(€İ¥¹‘½Ü¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È ‰•™½É•¥¹ÍÑ…±±ÁÉ½µÁĞœ±•Ù•¹Ğôùí•Ù•¹Ğ¹ÁÉ•Ù•¹Ñ•™…Õ±Ğ ¤í¥¹ÍÑ…±±AÉ½µÁĞõ•Ù•¹Ğí¥¹ÍÑ…±±	ÕÑÑ½¸¹¡¥‘‘•¸õ™…±Í”íô¤ì(€¥¹ÍÑ…±±	ÕÑÑ½¸¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È ±¥¬œ±…Íå¹Œ ¤ôùí¥˜ …¥¹ÍÑ…±±AÉ½µÁĞ¥É•ÑÕÉ¸í¥¹ÍÑ…±±AÉ½µÁĞ¹ÁÉ½µÁĞ ¤í…İ…¥Ğ¥¹ÍÑ…±±AÉ½µÁĞ¹ÕÍ•É¡½¥”í¥¹ÍÑ…±±AÉ½µÁĞõ¹Õ±°í¥¹ÍÑ…±±	ÕÑÑ½¸¹¡¥‘‘•¸õÑÉÕ”íô¤ì(€İ¥¹‘½Ü¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È ¡…Í¡¡…¹”œ° ¤ôùí½¹ÍĞÉ½ÕÑ”õ±½…Ñ¥½¸¹¡…Í ¹Í±¥” Ä¤í¥˜¡É½ÕÑ”˜™É½ÕÑ”„ôõÍÑ…Ñ”¹Á…”¥íÍÑ…Ñ”¹Á…”õÉ½ÕÑ”íÉ•¹‘•ÉA…” ¤íõô¤ì(€¥˜ Í•ÉÙ¥•]½É­•Èœ¥¸¹…Ù¥…Ñ½È¥İ¥¹‘½Ü¹…‘‘Ù•¹Ñ1¥ÍÑ•¹•È ±½…œ° ¤ôù¹…Ù¥…Ñ½È¹Í•ÉÙ¥•]½É­•È¹É•¥ÍÑ•È œ¸½ÍÜ¹©Ìœ¤¹…Ñ   ¤ôùíô¤¤ì(€É•¹‘•ÉA…” ¤ì)ô¤ ¤ì(