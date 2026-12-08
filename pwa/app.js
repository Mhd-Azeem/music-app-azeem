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
    plays: read('plays', {}), listenMs: read('listenMs', 0), queue: [], index: -1, active: null, radio: false, shuffle:false, repeat:0,
    searchTimer: 0, searchSeq: 0, activation: read('activation', {email:'',status:'NOT_ACTIVATED'}),
    activationVerifiedAt: 0, activationBusy: false, activationTab: 'login',
    experience: read('experience','NORMAL'), theme: read('theme','CLASSIC')
  };
  const $ = s => document.querySelector(s);
  const page = $('#page'), audio = $('#audio'), player = $('#player');
  const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, char => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[char]));
  const formatTime = seconds => { if (!Number.isFinite(seconds)) return '0:00'; const n=Math.max(0,Math.floor(seconds)); return `${Math.floor(n/60)}:${String(n%60).padStart(2,'0')}`; };
  const art = track => track?.albumArtUrl || track?.image || '';
  const decodeText = value => { const node=document.createElement('textarea'); let text=String(value??''); for(let i=0;i<3;i++){node.innerHTML=text;const decoded=node.value;if(decoded===text)break;text=decoded;} return text; };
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
    return { id:String(song.id), name:decodeText(song.name)||'Unknown song', artistName:primary.map(a=>decodeText(a.name)).filter(Boolean).join(', ')||'Unknown artist', albumName:decodeText(song.album?.name)||'', albumArtUrl:bestImage?.url||bestImage?.link||'', audioUrl:stream?.url||stream?.link||'', durationSeconds:Number(song.duration)||0, language:decodeText(song.language)||'' };
  }
  function trackCard(track, index) {
    const safe=escapeHtml(JSON.stringify(track).replace(/</g,'\\u003c'));
    return `<article class="music-card"><img class="cover" loading="lazy" src="${escapeHtml(art(track))}" alt="${escapeHtml(track.name)} cover" onerror="this.style.visibility='hidden'"><div class="music-meta"><strong title="${escapeHtml(track.name)}">${escapeHtml(track.name)}</strong><small title="${escapeHtml(track.artistName)}">${escapeHtml(track.artistName)}</small><div class="track-actions"><button class="icon-btn ${isLiked(track.id)?'liked':''}" data-like="${escapeHtml(track.id)}" aria-label="${isLiked(track.id)?'Remove from':'Add to'} favorites">${isLiked(track.id)?'♥':'♡'}</button><button class="icon-btn" data-add="${escapeHtml(track.id)}" aria-label="Add to playlist">＋</button><button class="play-card" data-play="${index}" data-track='${safe}' aria-label="Play ${escapeHtml(track.name)}">▶</button></div></div></article>`;
  }
  function trackRow(track,index) {
    const safe=escapeHtml(JSON.stringify(track).replace(/</g,'\\u003c'));
    return `<article class="track-row" data-play="${index}" data-track='${safe}' tabindex="0" role="button" aria-label="Play ${escapeHtml(track.name)}"><img loading="lazy" src="${escapeHtml(art(track))}" alt="" onerror="this.style.visibility='hidden'"><div class="track-row-info"><strong>${escapeHtml(track.name)}</strong><small>${escapeHtml(track.artistName)}</small></div><button class="icon-btn ${isLiked(track.id)?'liked':''}" data-like="${escapeHtml(track.id)}" aria-label="Toggle favorite">${isLiked(track.id)?'♥':'♡'}</button><button class="icon-btn" data-add="${escapeHtml(track.id)}" aria-label="Add to playlist">＋</button><span class="row-play" aria-hidden="true">▶</span></article>`;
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
      ${section('Quick picks')}<div id="quickPicks" class="quick-grid"><p class="loading">Loading music…</p></div>
      ${section('To get you started')}<div id="starterTracks"></div>
      ${state.recent.length?`${section('Recently played')}${renderTracks(state.recent.slice(0,10),'recently played')}`:''}
      ${state.favorites.length?`${section('Favorites')}${renderTracks(state.favorites.slice(0,10),'favorites')}`:''}
      <div class="footer-note">Music catalog provided by the configured JioSaavn API. Playback history stays on this device.</div>`;
    const seq=++state.searchSeq;
    try {
      const json=await fetchJson('search/songs',{query:'Tamil hits',page:0,limit:16});
      if(seq!==state.searchSeq||state.page!=='home')return;
      const tracks=(json.data?.results||[]).map(normalize).filter(t=>t.audioUrl);
      const quick=$('#quickPicks'), starter=$('#starterTracks');
      if(quick)quick.innerHTML=tracks.slice(0,6).map((track,i)=>`<button class="quick-card" data-track='${escapeHtml(JSON.stringify(track))}' data-play-quick="${i}"><img src="${escapeHtml(art(track))}" alt="" onerror="this.style.visibility='hidden'"><span>${escapeHtml(track.name)}</span></button>`).join('');
      if(starter)starter.innerHTML=renderTracks(tracks.slice(0,10),'popular songs','carousel');
    } catch { if(state.page==='home')page.insertAdjacentHTML('beforeend','<p class="footer-note">Music is unavailable. Search again when you’re back online.</p>'); }
  }
  function renderSearch() {
    page.innerHTML=`${header('Search','Explore songs from the AZ Music catalog.')}<label class="searchbar"><span>⌕</span><input id="searchInput" type="search" placeholder="Songs, artists, albums…" autocomplete="off" aria-label="Search songs"></label><div id="searchResults"><div class="empty-state"><strong>What do you want to hear?</strong>Search by song title or artist name.</div></div>`;
    $('#searchInput').addEventListener('input', event=>{ clearTimeout(state.searchTimer); const query=event.target.value.trim(); if(query.length<2){$('#searchResults').innerHTML='<div class="empty-state"><strong>What do you want to hear?</strong>Enter at least two characters.</div>';return;} $('#searchResults').innerHTML='<p class="loading">Finding your music…</p>'; state.searchTimer=setTimeout(()=>searchTracks(query),280); });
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
    page.innerHTML=`<div class="radio-toolbar"><button class="icon-btn" data-page="home" aria-label="Back">‹</button><strong>AzRadioFM</strong></div>${header('Stations','Choose a station and listen live.')}<div class="tabs"><button class="tab-btn active" data-radio-filter="All">Sri Lanka</button><button class="tab-btn" data-radio-filter="Tamil">Tamil</button><button class="tab-btn" data-radio-filter="Sinhala">Sinhala</button><button class="tab-btn" data-radio-filter="English">English</button></div><div id="stationGrid" class="station-grid">${stations.map((s,i)=>`<article class="station-card" data-language="${s.details.split(' · ')[0]}"><div class="station-emblem">◉</div><strong>${escapeHtml(s.name)}</strong><small>${escapeHtml(s.details)}</small><button class="primary-btn" data-radio="${i}">▶ Listen live</button></article>`).join('')}</div><p class="footer-note">Live streams are supplied by station providers. Availability may vary by region and network.</p>`;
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
        <article class="replay-card replay-wide" style="min-height:130px;display:flex;align-items:center;gap:18px"><img src="icons/icon.svg" alt="AZ Music" style="width:54px;height:54px"><div><div class="replay-number">AZ MUSIC</div><div class="replay-label" style="font-size:16px;margin-top:9px;color:var(--ink)">Your sound. Your story.</div></div></article>
      </div><p class="footer-note">Replay starts counting when you listen in this browser. It does not import your Android app’s listening history. Use the share button to share this page.</p>`;
  }
  function renderSettings() {
    page.innerHTML=`${header('Settings')}<div class="settings-card"><h2>Account & access</h2><p class="subhead">${escapeHtml(state.activation.email || 'No email signed in')} · ${escapeHtml(state.activation.status)}</p><button class="primary-btn" data-page="activation">Email Activation</button>${state.activation.email?'<button class="text-btn" id="logoutActivation">Log out</button>':''}</div><div class="settings-card"><h2>Experience</h2><label for="experienceMode">App mode</label><select id="experienceMode"><option value="NORMAL">Normal</option><option value="MINIMAL">Minimal</option></select><label for="themeMode">Theme</label><select id="themeMode">${['CLASSIC','MARVEL','PINK','BLACK','GREY','OCEAN','SUNSET','LIQUID','LIQUID_PURPLE','LIQUID_ROSE'].map(t=>`<option value="${t}">${t.replaceAll('_',' ')}</option>`).join('')}</select></div><div class="settings-card"><h2>Music service</h2><label for="apiInput">JioSaavn API base URL</label><input id="apiInput" value="${escapeHtml(state.api)}" spellcheck="false"><button id="saveApi" class="primary-btn">Save address</button><p class="footer-note">Your browser collections and Replay stay on this device. Android-only playback controls require the APK.</p></div>`;
    $('#experienceMode').value=state.experience;$('#themeMode').value=state.theme;
  }
  function renderActivation(message='') {
    const record=state.activation;
    page.innerHTML=`<div class="activation-screen"><div class="activation-heading"><img src="icons/icon.svg" alt=""><h1>Email Activation</h1><p>Your music. Your world.</p></div><div class="activation-card">${record.email?`<h2>${escapeHtml(record.status==='ACTIVE'?'Access active':record.status==='PENDING'?'Approval pending':record.status==='EXPIRED'?'Access expired':'Access unavailable')}</h2><p>${escapeHtml(record.email)}</p><p>${record.status==='PENDING'?'Your request is awaiting admin approval.':record.status==='ACTIVE'?'Your music is ready.':'Contact the administrator or submit a new request.'}</p><button class="primary-btn" id="checkActivation">Check status</button><button class="text-btn" id="logoutActivation">Use another email</button>`:`<div class="tabs"><button class="tab-btn ${state.activationTab==='login'?'active':''}" data-activation-tab="login">Login</button><button class="tab-btn ${state.activationTab==='register'?'active':''}" data-activation-tab="register">Register</button></div><h2>${state.activationTab==='login'?'Welcome back':'Request access'}</h2><form id="activationForm"><label for="activationEmail">Email address</label><input id="activationEmail" type="email" required autocomplete="email" placeholder="you@example.com"><button class="primary-btn" type="submit" ${state.activationBusy?'disabled':''}>${state.activationTab==='login'?'Check access':'Request activation'}</button></form>`}<p class="activation-message" role="status">${escapeHtml(message)}</p></div><button class="text-btn" data-page="radio">Open Radio FM</button></div>`;
  }
  async function activationRequest(path, options={}) {
    const response=await fetch(new URL(path,ACTIVATION_API),{...options,cache:'no-store'});
    const data=await response.json();if(!response.ok)throw new Error(data.error||`Activation service returned ${response.status}`);
    state.activation=data.activation;state.activationVerifiedAt=Date.now();save('activation',state.activation);return data.activation;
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
    if(!track){page.innerHTML=`<div class="now-toolbar"><button class="icon-btn" data-page="home" aria-label="Close">⌄</button><strong>Now Playing</strong></div><div class="empty-state"><strong>Nothing is playing</strong>Choose a song from Home or Search first.</div>`;return;}
    page.innerHTML=`<div class="now-toolbar"><button class="icon-btn" id="collapseNow" aria-label="Collapse player">⌄</button><strong>Now Playing</strong><button class="icon-btn" data-page="library" aria-label="Open library">⋮</button></div><div class="now-content"><img class="now-art" src="${escapeHtml(art(track)||'icons/icon.svg')}" alt="${escapeHtml(track.name)} album art"><div class="now-track-info"><div><strong>${escapeHtml(track.name)}</strong><small>${escapeHtml(track.artistName)}</small></div><button id="npFavorite" class="icon-btn ${isLiked(track.id)?'liked':''}" aria-label="Favorite">${isLiked(track.id)?'♥':'♡'}</button></div><input id="nowSeek" class="now-seek" type="range" min="0" max="100" value="0" aria-label="Seek song"><div class="now-times"><span id="nowElapsed">0:00</span><span id="nowDuration">${formatTime(audio.duration||track.durationSeconds)}</span></div><div class="now-controls"><button id="npShuffle" class="icon-btn ${state.shuffle?'liked':''}" aria-label="Shuffle">⤨</button><button id="npPrev" aria-label="Previous track">|◀</button><button id="npPlay" class="np-play" aria-label="Play">${audio.paused?'▶':'Ⅱ'}</button><button id="npNext" aria-label="Next track">▶|</button><button id="npRepeat" class="icon-btn ${state.repeat?'liked':''}" aria-label="Repeat">${state.repeat===2?'↻¹':'↻'}</button></div><div class="now-actions"><button>◷<span>Sleep timer</span></button><button>☷<span>Lyrics</span></button><button data-page="library">＋<span>Add to playlist</span></button></div></div>`;
    updateNowPlaying();
  }
  function updateNowPlaying(){const seek=$('#nowSeek');if(!seek)return;seek.value=String(audio.duration?audio.currentTime/audio.duration*100:0);$('#nowElapsed').textContent=formatTime(audio.currentTime);$('#nowDuration').textContent=formatTime(audio.duration||state.active?.durationSeconds);$('#npPlay').textContent=audio.paused?'▶':'Ⅱ';}
  function renderPage() {
    document.body.classList.toggle('radio-mode',state.page==='radio');
    document.body.classList.toggle('now-playing-mode',state.page==='nowplaying');
    document.body.dataset.theme=state.theme.toLowerCase();document.body.classList.toggle('minimal-mode',state.experience==='MINIMAL');
    switch(state.page){case 'activation':renderActivation();break;case 'search':renderSearch();break;case 'library':renderLibrary();break;case 'radio':renderRadio();break;case 'replay':renderReplay();break;case 'settings':renderSettings();break;case 'nowplaying':renderNowPlaying();break;default:state.page='home';renderHome();}
    document.querySelectorAll('[data-page]').forEach(button=>button.classList.toggle('active',button.dataset.page===state.page));
  }
  function updatePlayer() {
    if(!state.active)return; player.hidden=false; $('#playerArt').src=art(state.active)||'icons/icon.svg'; $('#playerTitle').textContent=state.active.name; $('#playerArtist').textContent=state.active.artistName; $('#playBtn').textContent=audio.paused?'▶':'Ⅱ'; $('#playBtn').setAttribute('aria-label',audio.paused?'Play':'Pause'); $('#playerFav').textContent=isLiked(state.active.id)?'♥':'♡'; $('#playerFav').classList.toggle('liked',isLiked(state.active.id));
    if(Number.isFinite(audio.duration)){ $('#seek').value=String(audio.currentTime/audio.duration*100||0); $('#elapsed').textContent=formatTime(audio.currentTime); $('#duration').textContent=formatTime(audio.duration); }
    updateNowPlaying();
  }
  function addRecent(track) { state.recent=[track,...state.recent.filter(t=>t.id!==track.id)].slice(0,40); save('recent',state.recent); }
  async function playTrack(track, queue=[track], index=0) {
    if(!track?.audioUrl){toast('This track has no playable stream.');return;}
    if(!await verifyActivation()){setPage('activation');return;}
    state.radio=false;state.queue=queue;state.index=index;state.active=track;audio.src=track.audioUrl;audio.play().then(()=>{addRecent(track);state.plays[track.id]??={track,count:0};state.plays[track.id].track=track;state.plays[track.id].count++;save('plays',state.plays);updatePlayer();}).catch(()=>toast('Playback could not start. Tap play to try again.'));updatePlayer();
    if('mediaSession' in navigator){navigator.mediaSession.metadata=new MediaMetadata({title:track.name,artist:track.artistName,album:track.albumName||'AZ Music',artwork:art(track)?[{src:art(track),sizes:'512x512'}]:[]});navigator.mediaSession.setActionHandler('play',()=>verifyActivation().then(ok=>{if(ok)audio.play();}));navigator.mediaSession.setActionHandler('pause',()=>audio.pause());navigator.mediaSession.setActionHandler('previoustrack',previous);navigator.mediaSession.setActionHandler('nexttrack',next);}
  }
  function next(){if(!state.queue.length)return;if(state.repeat===2){audio.currentTime=0;audio.play().catch(()=>{});return;}const idx=state.shuffle?Math.floor(Math.random()*state.queue.length):(state.index+1)%state.queue.length;playTrack(state.queue[idx],state.queue,idx);}
  function previous(){if(audio.currentTime>3){audio.currentTime=0;return;}if(!state.queue.length)return;const idx=(state.index-1+state.queue.length)%state.queue.length;playTrack(state.queue[idx],state.queue,idx);}
  function playRadio(station){state.radio=true;state.active={id:station.id,name:station.name,artistName:station.details,albumArtUrl:'icons/icon.svg'};state.queue=[state.active];state.index=0;audio.src=station.stream;audio.play().then(()=>toast(`Now playing ${station.name}`)).catch(()=>toast('This station stream is not available right now.'));updatePlayer();if('mediaSession' in navigator)navigator.mediaSession.metadata=new MediaMetadata({title:station.name,artist:station.details,album:'AZ Music Radio',artwork:[{src:new URL('icons/icon.svg',location.href).href}]});}
  function toggleLike(track) { if(isLiked(track.id))state.favorites=state.favorites.filter(t=>t.id!==track.id);else state.favorites.unshift(track);save('favorites',state.favorites);renderPage();updatePlayer();toast(isLiked(track.id)?'Added to favorites':'Removed from favorites'); }
  function startSelected(button){const track=JSON.parse(button.dataset.track);const cards=[...button.closest('.music-grid,.track-list,.quick-grid').querySelectorAll('[data-track]')];const queue=cards.map(b=>JSON.parse(b.dataset.track));playTrack(track,queue,Number(button.dataset.play??button.dataset.playQuick??0));}
  document.addEventListener('click',event=>{
    const nav=event.target.closest('[data-page]');if(nav){setPage(nav.dataset.page);return;}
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
    if(event.target.closest('#npShuffle')){state.shuffle=!state.shuffle;$('#npShuffle').classList.toggle('liked',state.shuffle);return;}
    if(event.target.closest('#npRepeat')){state.repeat=(state.repeat+1)%3;$('#npRepeat').classList.toggle('liked',state.repeat>0);$('#npRepeat').textContent=state.repeat===2?'↻¹':'↻';return;}
    const activationTab=event.target.closest('[data-activation-tab]');if(activationTab){state.activationTab=activationTab.dataset.activationTab;renderActivation();return;}
    if(event.target.id==='checkActivation'){verifyActivation(true).then(ok=>{if(ok)setPage('home');else if(state.page==='activation')renderActivation('Still awaiting approval or unable to verify.');});return;}
    if(event.target.id==='logoutActivation'){audio.pause();state.activation={email:'',status:'NOT_ACTIVATED'};state.activationVerifiedAt=0;save('activation',state.activation);setPage('activation');return;}
    const radio=event.target.closest('[data-radio]');if(radio){playRadio(stations[Number(radio.dataset.radio)]);return;}
    const radioFilter=event.target.closest('[data-radio-filter]');if(radioFilter){document.querySelectorAll('[data-radio-filter]').forEach(b=>b.classList.toggle('active',b===radioFilter));document.querySelectorAll('.station-card').forEach(card=>{card.hidden=radioFilter.dataset.radioFilter!=='All'&&card.dataset.language!==radioFilter.dataset.radioFilter;});return;}
    const genre=event.target.closest('.genre-chip');if(genre){document.querySelectorAll('.genre-chip').forEach(b=>b.classList.toggle('selected',b===genre));const query=genre.dataset.language==='All'?'Tamil hits':`${genre.dataset.language} hits`;fetchJson('search/songs',{query,page:0,limit:16}).then(json=>{if(state.page!=='home')return;const tracks=(json.data?.results||[]).map(normalize).filter(t=>t.audioUrl);const quick=$('#quickPicks'),starter=$('#starterTracks');if(quick)quick.innerHTML=tracks.slice(0,6).map((track,i)=>`<button class="quick-card" data-track='${escapeHtml(JSON.stringify(track))}' data-play-quick="${i}"><img src="${escapeHtml(art(track))}" alt=""><span>${escapeHtml(track.name)}</span></button>`).join('');if(starter)starter.innerHTML=renderTracks(tracks.slice(0,10),'popular songs','carousel');}).catch(()=>toast('Music is unavailable right now.'));return;}
    const tab=event.target.closest('[data-library-tab]');if(tab){renderLibrary(tab.dataset.libraryTab);return;}
    if(event.target.id==='createPlaylist'){const name=prompt('Name your playlist');if(name?.trim()){state.playlists.push({name:name.trim(),tracks:[]});save('playlists',state.playlists);renderLibrary('Playlists');}return;}
    const playlist=event.target.closest('[data-playlist]');if(playlist){const item=state.playlists[Number(playlist.dataset.playlist)];if(!item)return;page.innerHTML=`${header(escapeHtml(item.name),`${item.tracks.length} songs`)}<div class="tabs"><button class="tab-btn" id="backLibrary">← Your Library</button></div>${renderTracks(item.tracks,'playlist songs')}<button class="text-btn" id="deletePlaylist" data-index="${playlist.dataset.playlist}">Delete playlist</button>`;$('#backLibrary').onclick=()=>renderLibrary('Playlists');$('#deletePlaylist').onclick=()=>{state.playlists.splice(Number(playlist.dataset.playlist),1);save('playlists',state.playlists);renderLibrary('Playlists');};return;}
    if(event.target.id==='shareReplay'){const url=location.href;if(navigator.share)navigator.share({title:'My AZ Music Replay',text:'My listening story with AZ Music',url}).catch(()=>{});else navigator.clipboard?.writeText(url).then(()=>toast('Replay link copied'));return;}
    if(event.target.id==='saveApi'){const value=$('#apiInput').value.trim();try{const url=new URL(value);if(!['https:','http:'].includes(url.protocol))throw new Error();state.api=url.href.endsWith('/')?url.href:`${url.href}/`;localStorage.setItem('azmusic.api',state.api);toast('Music service address saved');setPage('home');}catch{toast('Enter a valid HTTP or HTTPS address');}return;}
    if(event.target.id==='profileBtn'){setPage('settings');return;}
  });
  document.addEventListener('keydown',event=>{if((event.key==='Enter'||event.key===' ')&&event.target.matches('.track-row')){event.preventDefault();event.target.click();}});
  document.addEventListener('submit',async event=>{if(event.target.id!=='activationForm')return;event.preventDefault();const email=$('#activationEmail').value.trim().toLowerCase();state.activationBusy=true;renderActivation('Checking access…');try{let record;if(state.activationTab==='register')record=await activationRequest('activation/request',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({email,deviceId:installationId})});else{const url=new URL('activation/status',ACTIVATION_API);url.searchParams.set('email',email);url.searchParams.set('deviceId',installationId);record=await activationRequest(url);if(record.status==='NOT_ACTIVATED'){state.activation={email:'',status:'NOT_ACTIVATED'};save('activation',state.activation);throw new Error('This email is not registered. Use Register to request access.');}}if(record.status==='ACTIVE')setPage('home');else renderActivation();}catch(error){renderActivation(error.message||'Could not contact activation service.');}finally{state.activationBusy=false;}});
  document.addEventListener('change',event=>{if(event.target.id==='experienceMode'){state.experience=event.target.value;save('experience',state.experience);renderPage();}if(event.target.id==='themeMode'){state.theme=event.target.value;save('theme',state.theme);renderPage();}});
  $('#playBtn').addEventListener('click',async()=>{if(audio.paused){if(!state.radio&&!await verifyActivation()){setPage('activation');return;}audio.play().catch(()=>toast('Playback could not start.'));}else audio.pause();});
  $('#nextBtn').addEventListener('click',next);$('#prevBtn').addEventListener('click',previous);
  $('#playerFav').addEventListener('click',()=>{if(state.active&&!state.radio)toggleLike(state.active);});
  $('#seek').addEventListener('input',event=>{if(Number.isFinite(audio.duration))audio.currentTime=audio.duration*Number(event.target.value)/100;});
  document.addEventListener('input',event=>{if(event.target.id==='nowSeek'&&Number.isFinite(audio.duration))audio.currentTime=audio.duration*Number(event.target.value)/100;});
  audio.addEventListener('timeupdate',updatePlayer);audio.addEventListener('loadedmetadata',updatePlayer);audio.addEventListener('play',updatePlayer);audio.addEventListener('pause',updatePlayer);audio.addEventListener('ended',next);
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
  if('serviceWorker' in navigator)window.addEventListener('load',()=>navigator.serviceWorker.register('./sw.js').catch(()=>{}));
  if(!state.activation.email&&state.page!=='radio')state.page='activation';
  renderPage();
  if(state.activation.email&&state.page!=='radio')verifyActivation(true).then(ok=>{if(!ok)setPage('activation');});
})();
