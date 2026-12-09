/* Una sola página pública para todas las secciones; mantener la vista previa de Tebex. */
(function(){
  var params=new URLSearchParams(location.search);
  document.querySelectorAll('a[href]').forEach(function(link){
    try {
      var target=new URL(link.getAttribute('href'),location.href);
      if(target.origin!==location.origin || !/^\/(tienda\/?)?$/.test(target.pathname))return;
      params.forEach(function(value,key){if(key!=='catalog' && key!=='thunder_return' && !target.searchParams.has(key))target.searchParams.append(key,value);});
      link.href=target.pathname+target.search+target.hash;
    }catch(_){}
  });
})();

/* Identificación nativa de Tebex con retorno a la categoría elegida. */
(function(){
 var key='thunder-catalog-login-return-v2';
 function remove(){try{sessionStorage.removeItem(key);}catch(_){}}
 function safe(path){try{if(typeof path!=='string')return null;var url=new URL(path,location.origin);if(url.origin!==location.origin || !/^\/(tienda\/?)?$/.test(url.pathname) || url.hash && !/^#market-category-[A-Za-z0-9_-]+$/.test(url.hash))return null;url.searchParams.delete('thunder_return');return url.pathname+url.search+url.hash;}catch(_){return null;}}
 function read(){try{var raw=sessionStorage.getItem(key);if(!raw)return null;var pending=JSON.parse(raw),path=safe(pending.path);if(!path || !Number.isFinite(pending.created) || Date.now()-pending.created>900000 || pending.created>Date.now()){remove();return null;}return path;}catch(_){remove();return null;}}
 function remember(path){path=safe(path);if(!path)return;try{sessionStorage.setItem(key,JSON.stringify({path:path,created:Date.now()}));}catch(_){}}
 function ready(){
  var params=new URLSearchParams(location.search),fromQuery=safe(params.get('thunder_return')),pending=fromQuery || read(),confirmed=document.querySelector('[data-thunder-confirmed-user]'),state=document.getElementById('tz-basket-state'),user=confirmed && confirmed.getAttribute('data-thunder-confirmed-user') || state && state.dataset.user || '',gate=document.querySelector('[data-thunder-catalog-login]');
  if(user.trim()){
   var next=pending;document.querySelectorAll('[data-catalog-continue]').forEach(function(link){link.href=next || '/';});if(!next)return;remove();if(location.pathname+location.search+location.hash!==next)location.replace(next);return;
  }
  if(!gate)return;
  var destination=/^\/(tienda\/?)?$/.test(location.pathname)?safe(location.pathname+location.search+location.hash):pending || '/';remember(destination);
  if(/^\/(tienda\/?)?$/.test(location.pathname)){
   var nativeLogin=new URL('/login',location.origin);params.forEach(function(value,name){if(name!=='catalog' && name!=='thunder_return')nativeLogin.searchParams.append(name,value);});nativeLogin.searchParams.set('thunder_return',destination);location.replace(nativeLogin.pathname+nativeLogin.search);return;
  }
  var form=gate.querySelector('form'),input=gate.querySelector('[name=ign]'),bedrock=gate.querySelector('[data-catalog-bedrock]'),prefix=gate.dataset.bedrockPrefix || '.',badge=gate.querySelector('[data-catalog-prefix]'),toggle=gate.querySelector('[data-catalog-platform-toggle]'),timer=null,bedrockMode=false;
  if(!form || !input)return;
  function mode(isBedrock){bedrockMode=!!isBedrock;if(bedrock)bedrock.value=bedrockMode?'1':'0';if(badge)badge.hidden=!bedrockMode;if(toggle){toggle.setAttribute('aria-pressed',String(bedrockMode));toggle.textContent=bedrockMode?'Bedrock (.)':'Java';}input.style.paddingLeft=bedrockMode?'28px':'';input.setCustomValidity('');input.placeholder=bedrockMode?'Nick de Bedrock':'Introduce tu nick de Minecraft';}
  if(toggle){toggle.addEventListener('click',function(){mode(!bedrockMode);input.focus();});}
  input.addEventListener('input',function(){input.setCustomValidity('');});
  form.addEventListener('submit',function(event){var nick=input.value.trim();input.setCustomValidity('');if(!nick || !bedrockMode && !/^[A-Za-z0-9_]{3,16}$/.test(nick)){event.preventDefault();input.setCustomValidity(bedrockMode?'Introduce tu nombre de Bedrock.':'Java: entre 3 y 16 letras, números o guiones bajos.');input.reportValidity();return;}if(bedrockMode && prefix && nick.indexOf(prefix)!==0)nick=prefix+nick;input.value=nick;remember(destination);});
  mode(false);
 }
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',ready,{once:true});else ready();
})();
