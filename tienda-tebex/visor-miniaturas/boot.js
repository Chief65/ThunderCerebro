/* ThunderPets: arranque verificable, dependencias locales y respaldo Canvas 2D. */
(() => {
  'use strict';
  const params=new URLSearchParams(location.search);
  const embed=params.get('embed')==='1',hideHud=params.get('hud')==='0';
  const container=document.getElementById('canvas-container');
  const status=document.getElementById('viewer-status');
  const statusText=document.getElementById('viewer-status-text');
  const retry=document.getElementById('viewer-retry');
  const tabs=document.getElementById('pet-tabs');
  const rotate=document.getElementById('btn-autorotate');
  const skinBox=document.getElementById('skin-box');
  const skinInput=document.getElementById('skin-nick');
  const skinButton=document.getElementById('btn-skin');
  let manifest=null,engine=null,currentId='',skin=params.get('skin')||'',mode='loading',generation=0,paintFallback=null;
  document.documentElement.classList.toggle('embed',embed);
  if(embed){document.body.classList.remove('standalone');document.documentElement.style.background='transparent';document.body.style.background='transparent';container.style.background='transparent';}
  if(!embed)document.body.classList.add('standalone');
  if(embed)tabs.classList.add('hidden');
  if(hideHud){document.querySelector('.hud-top').classList.add('hidden');document.querySelector('.hud-bottom').classList.add('hidden');}
  function notify(state){if(parent!==window)parent.postMessage({type:'thunderpets-viewer',status:state,mode,pet:currentId},'*');}
  function loading(message){status.classList.remove('hidden');retry.classList.add('hidden');statusText.textContent=message;}
  function ready(){status.classList.add('hidden');notify('ready');}
  function failure(error){console.error('[ThunderPets]',error);mode='error';loading(error.message||'No se pudo cargar la mascota.');retry.classList.remove('hidden');notify('error');}
  function timeout(promise,milliseconds,message){let timer;return Promise.race([promise,new Promise((_,reject)=>{timer=setTimeout(()=>reject(new Error(message)),milliseconds);})]).finally(()=>clearTimeout(timer));}
  async function readManifest(){
    const abort=new AbortController(),timer=setTimeout(()=>abort.abort(),10000);
    try{
      const response=await fetch('./pets.json',{signal:abort.signal,cache:'no-cache'});
      if(!response.ok)throw new Error('No se encuentra pets.json (HTTP '+response.status+').');
      const data=await response.json();
      if(!data||typeof data!=='object'||!Object.keys(data).length)throw new Error('El manifiesto de mascotas está vacío.');
      for(const pet of Object.values(data))if(!pet.assets||!pet.assets.head)throw new Error('Falta la textura de cabeza de una mascota.');
      return data;
    }catch(error){if(error.name==='AbortError')throw new Error('pets.json no responde. Comprueba la publicación.');throw error;}
    finally{clearTimeout(timer);}
  }
  function localAsset(path){const url=new URL(path,location.href);if(url.origin!==location.origin)throw new Error('Ruta de textura externa no válida.');return url.href;}
  function image(url){
    return new Promise((resolve,reject)=>{
      const img=new Image();img.crossOrigin='anonymous';
      const timer=setTimeout(()=>{img.onload=img.onerror=null;reject(new Error('La textura no responde: '+url));},8000);
      img.onload=()=>{clearTimeout(timer);resolve(img);};img.onerror=()=>{clearTimeout(timer);reject(new Error('No se encuentra la textura: '+url));};img.src=url;
    });
  }
  async function render2D(id,nick){
    const version=++generation,pet=manifest[id];if(!pet)throw new Error('Mascota no registrada.');
    loading('Cargando vista previa…');
    const headSource=pet.isPlayerSkin&&/^[A-Za-z0-9_]{3,16}$/.test(nick)?image('https://mc-heads.net/skin/'+encodeURIComponent(nick)).catch(()=>image(localAsset(pet.assets.head))):image(localAsset(pet.assets.head));
    const [head,armor,item]=await Promise.all([headSource,pet.assets.armor?image(localAsset(pet.assets.armor)):null,pet.assets.item?image(localAsset(pet.assets.item)):null]);
    if(version!==generation)return;
    const canvas=document.createElement('canvas');canvas.style.background='transparent';canvas.setAttribute('aria-label','Vista previa 2D de '+pet.name);
    container.replaceChildren(canvas);container.setAttribute('aria-label','Vista previa 2D de '+pet.name);
    paintFallback=()=>{
      const width=Math.max(1,container.clientWidth),height=Math.max(1,container.clientHeight),ratio=Math.min(devicePixelRatio||1,2);
      canvas.width=Math.round(width*ratio);canvas.height=Math.round(height*ratio);
      const ctx=canvas.getContext('2d');if(!ctx)throw new Error('Este navegador no permite dibujar la vista previa.');
      const scale=Math.min(width/360,height/360)*ratio;
      ctx.setTransform(1,0,0,1,0,0);ctx.clearRect(0,0,canvas.width,canvas.height);
      ctx.setTransform(scale,0,0,scale,canvas.width/2,canvas.height/2);ctx.imageSmoothingEnabled=false;
      if(armor){
        ctx.drawImage(armor,20,20,8,12,-36,-5,72,104);
        ctx.drawImage(armor,44,20,4,12,-73,-5,36,102);
        ctx.save();ctx.translate(73,0);ctx.scale(-1,1);ctx.drawImage(armor,44,20,4,12,0,-5,36,102);ctx.restore();
      }
      if(item){ctx.save();ctx.translate(-64,52);ctx.rotate(-.25);ctx.drawImage(item,-42,-42,90,90);ctx.restore();}
      ctx.drawImage(head,8,8,8,8,-50,-105,100,100);
      if(head.width>=64&&head.height>=32)ctx.drawImage(head,40,8,8,8,-54,-109,108,108);
    };
    paintFallback();mode='2d';rotate.disabled=true;rotate.textContent='Vista 2D';rotate.classList.remove('active');ready();
  }
  async function fallback(error){
    console.warn('[ThunderPets] Vista 3D no disponible; usando vista 2D.',error);
    if(engine){engine.dispose();engine=null;}
    mode='2d';await render2D(currentId,skin);
  }
  function updateUI(){
    for(const button of tabs.querySelectorAll('button'))button.classList.toggle('active',button.dataset.id===currentId);
    skinBox.classList.toggle('hidden',embed||!manifest[currentId].isPlayerSkin);
  }
  async function select(id,nick=skin){
    if(!manifest[id])return;currentId=id;skin=nick;updateUI();loading('Cargando mascota…');
    try{if(engine)await engine.loadPet(id,skin);else await render2D(id,skin);}
    catch(error){try{await fallback(error);}catch(fallbackError){failure(fallbackError);}}
  }
  async function boot(){
    loading('Cargando mascota…');mode='loading';
    try{
      manifest=await readManifest();currentId=Object.hasOwn(manifest,params.get('pet'))?params.get('pet'):Object.keys(manifest)[0];
      tabs.replaceChildren();
      for(const [id,pet] of Object.entries(manifest)){
        const button=document.createElement('button');button.type='button';button.className='btn pet-tab';button.dataset.id=id;button.textContent=pet.name;
        button.disabled=true;button.addEventListener('click',()=>select(id));tabs.appendChild(button);
      }
      updateUI();
      try{
        const module=await timeout(import('./viewer.js'),12000,'El módulo 3D no responde.');
        mode='3d';engine=await module.startViewer({manifest,petId:currentId,skin,onReady:()=>ready(),onError:error=>fallback(error).catch(failure)});
        rotate.disabled=false;rotate.textContent='⟳ 360°';rotate.classList.toggle('active',engine.getAutoRotate());
      }catch(error){await fallback(error);}
      for(const button of tabs.querySelectorAll('button'))button.disabled=false;
    }catch(error){failure(error);}
  }
  rotate.addEventListener('click',()=>{if(!engine)return;engine.setAutoRotate(!engine.getAutoRotate());rotate.classList.toggle('active',engine.getAutoRotate());});
  skinButton.addEventListener('click',()=>select(currentId,skinInput.value.trim()));
  skinInput.addEventListener('keydown',event=>{if(event.key==='Enter')skinButton.click();});
  retry.addEventListener('click',()=>location.reload());
  window.addEventListener('resize',()=>{if(mode==='2d'&&paintFallback)try{paintFallback();}catch(error){failure(error);}});
  window.addEventListener('pagehide',()=>{generation++;if(engine){engine.dispose();engine=null;}});
  window.addEventListener('pageshow',event=>{if(event.persisted)boot();});
  boot();
})();
