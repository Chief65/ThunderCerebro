/* Carga compartida y acotada de skins: reutiliza imágenes, limita concurrencia y cambia de proveedor. */
(function(){
 'use strict';if(window.thunderSkins)return;
 var cache=new Map(),queue=[],active=0,activeAvatars=0;
 function safe(value){if(!value)return '';try{var u=new URL(value,location.href);return u.protocol==='https:' || u.origin===location.origin?u.href:'';}catch(_){return '';}}
 function pump(){while(active<4 && queue.length){var at=queue.findIndex(function(job){return job.kind==='skin' || activeAvatars<3;});if(at<0)return;var job=queue.splice(at,1)[0];active++;if(job.kind==='avatar')activeAvatars++;(function(job){job.start(function(){active--;if(job.kind==='avatar')activeAvatars--;pump();});})(job);}}
 function load(identity,options){options=options || {};identity=String(identity || '').trim();var nativeURL=safe(options.nativeURL || ''),uuid=(nativeURL.match(/(?:avatar|bust|helm|head|body|player|skin)\/([a-f0-9-]{32,36})(?:[/?]|$)/i) || [])[1],who=uuid || identity.replace(/^\./,''),kind=options.kind==='skin'?'skin':'avatar',key=kind+'|'+who+'|'+(kind==='avatar'?nativeURL:''),old=cache.get(key);
  if(old && Date.now()-old.at<(old.failed?30000:600000))return old.promise;
  var sources=[],valid=/^[A-Za-z0-9_ -]{1,36}$/.test(who),id=encodeURIComponent(who);
  if(kind==='avatar' && nativeURL)sources.push(nativeURL);
  if(valid){if(kind==='skin'){sources.push('https://minotar.net/skin/'+id,'https://mc-heads.net/skin/'+id);if(uuid)sources.push('https://crafatar.com/skins/'+uuid);}else sources.push('https://mc-heads.net/avatar/'+id+'/48','https://minotar.net/avatar/'+id+'/48');}
  if(kind==='avatar' && options.fallback)sources.push(safe(options.fallback));sources=Array.from(new Set(sources.filter(Boolean)));
  var fallbackURL=safe(options.fallback || ''),entry={at:Date.now(),failed:false};entry.promise=new Promise(function(resolve){queue.push({kind:kind,start:function(done){var index=0,finished=false;
   function finish(image){if(finished)return;finished=true;entry.failed=!image || !!fallbackURL && image.src===fallbackURL;entry.at=Date.now();resolve(image);done();}
   function next(){if(index>=sources.length){finish(null);return;}var image=new Image(),settled=false,timer;
    function advance(){if(settled)return;settled=true;clearTimeout(timer);image.onload=image.onerror=null;next();}
    if(kind==='skin')image.crossOrigin='anonymous';image.decoding='async';
    image.onload=function(){if(settled)return;if(!image.naturalWidth || kind==='skin' && (image.naturalWidth!==64 || [32,64].indexOf(image.naturalHeight)<0)){advance();return;}settled=true;clearTimeout(timer);image.onload=image.onerror=null;finish(image);};image.onerror=advance;timer=setTimeout(advance,2500);image.src=sources[index++];
   }next();}});pump();});cache.set(key,entry);if(cache.size>128)cache.delete(cache.keys().next().value);return entry.promise;
 }
 window.thunderSkins={load:load};
})();
