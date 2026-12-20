/* YOU STUDIO DAW expansion — original implementation. */
(() => {
  const $ = id => document.getElementById(id);
  const notes = ["C5","B4","A#4","A4","G#4","G4","F#4","F4","E4","D#4","D4","C#4","C4"];
  let piano = Array.from({length:13},()=>Array(16).fill(0));
  let clips = Array.from({length:4},()=>Array(8).fill(0));
  let audio;
  const freq = n => 440 * Math.pow(2, (n - 69) / 12);
  const midi = name => { const m=name.match(/^([A-G])(#?)(\d)$/); const sem={C:0,D:2,E:4,F:5,G:7,A:9,B:11}; return (Number(m[3])+1)*12+sem[m[1]]+(m[2]?1:0); };
  function tone(name, duration=.28) {
    audio ||= new (window.AudioContext||window.webkitAudioContext)();
    audio.resume();
    const o=audio.createOscillator(), g=audio.createGain();
    o.type="sawtooth"; o.frequency.value=freq(midi(name));
    g.gain.setValueAtTime(.0001,audio.currentTime);
    g.gain.exponentialRampToValueAtTime(.13,audio.currentTime+.015);
    g.gain.exponentialRampToValueAtTime(.0001,audio.currentTime+duration);
    o.connect(g);g.connect(audio.destination);o.start();o.stop(audio.currentTime+duration+.02);
  }
  function renderPiano(){
    const host=$("pianoGrid"); if(!host)return; host.innerHTML="";
    notes.forEach((name,r)=>{
      const label=document.createElement("div");label.className="key-label";label.textContent=name;host.append(label);
      piano[r].forEach((on,c)=>{
        const b=document.createElement("button");b.className="note-cell"+(on?" note-on":"")+(name.includes("#")?" black-key-row":"");
        b.setAttribute("aria-label",name+" beat "+(c+1));b.onclick=()=>{piano[r][c]^=1;renderPiano();persist();};host.append(b);
      });
    });
  }
  function renderPlaylist(){
    const host=$("playlistGrid"); if(!host)return;host.innerHTML="";
    clips.forEach((row,r)=>{const name=document.createElement("div");name.className="lane-label";name.textContent=["DRUMS","MELODY","BASS","FX"][r];host.append(name);
      row.forEach((on,c)=>{const b=document.createElement("button");b.className="clip-cell"+(on?" clip-on":"");b.textContent=on?"●":"";b.setAttribute("aria-label","Track "+(r+1)+", bar "+(c+1));b.onclick=()=>{clips[r][c]^=1;renderPlaylist();persist();};host.append(b);});
    });
  }
  function persist(){
    const old=JSON.parse(localStorage.getItem("you-studio-project")||"{}");
    localStorage.setItem("you-studio-project",JSON.stringify({...old,pianoRoll:piano,playlist:clips}));
    const s=$("saveState");if(s)s.textContent="Saved on this device";
  }
  function load(){
    try{const p=JSON.parse(localStorage.getItem("you-studio-project")||"{}");
      if(Array.isArray(p.pianoRoll)&&p.pianoRoll.length===13)piano=p.pianoRoll;
      if(Array.isArray(p.playlist)&&p.playlist.length===4)clips=p.playlist;
    }catch(e){}
    renderPiano();renderPlaylist();
  }
  $("pianoGrid")?.addEventListener("dblclick",e=>{const b=e.target.closest(".note-cell");if(!b)return;const idx=[...$("pianoGrid").children].indexOf(b);const row=Math.floor(idx/17);if(notes[row])tone(notes[row]);});
  $("previewNotes")?.addEventListener("click",()=>{let t=0;notes.forEach((n,r)=>piano[r].forEach((on,c)=>{if(on)setTimeout(()=>tone(n),t+c*125);}));});
  $("clearNotes")?.addEventListener("click",()=>{piano=piano.map(r=>r.map(()=>0));renderPiano();persist();});
  document.querySelectorAll("[data-daw-tab]").forEach(btn=>btn.addEventListener("click",()=>{
    document.querySelectorAll("[data-daw-tab]").forEach(x=>x.classList.toggle("active",x===btn));
    document.querySelectorAll(".daw-view").forEach(x=>x.hidden=x.id!==btn.dataset.dawTab);
  }));
  load();
})();