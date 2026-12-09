/* Header: solo cabeza del jugador identificado, sin recortar bustos ni dibujar brazos. */
(function(){
 'use strict';
 var placeholder='data:image/svg+xml,'+encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 8 8"><path fill="#8295ad" d="M0 0h8v8H0z"/><path fill="#475e79" d="M0 0h8v2H0z"/><path fill="#20334d" d="M1 3h2v1H1zm4 0h2v1H5zM3 6h2v1H3z"/></svg>');
 function initialize(){document.querySelectorAll('#tz-main-header .tz-header-account-control').forEach(update);}
 function update(account){
  var original=account.querySelector('.tz-header-auth-avatar img, img');if(!original)return;
  var state=document.getElementById('tz-basket-state'),confirmed=document.querySelector('[data-thunder-confirmed-user]'),name=account.querySelector('.tz-nav-cart-user'),nativeNick=String(state && state.dataset.user || confirmed && confirmed.dataset.thunderConfirmedUser || '').trim(),logout=account.querySelector('[href*="logout"],[data-logout]'),nick=(nativeNick || logout && name && name.textContent || '').trim();
  if(!/^(?:\.)?[A-Za-z0-9_ ]{1,32}$/.test(nick) || account.dataset.avatarSkin===nick && account.dataset.avatarRenderer==='head-flat-v1')return;
  var uuid=(original.src.match(/(?:avatar|bust|helm|head|body|player|skin)\/([a-f0-9-]{32,36})(?:[/?]|$)/i) || [])[1],identity=uuid || nick.replace(/^\./,''),headURL='https://mc-heads.net/avatar/'+encodeURIComponent(identity)+'/80';
  var frame=account.querySelector('.tz-header-auth-avatar');if(!frame){frame=document.createElement('span');original.replaceWith(frame);}frame.className='tz-header-auth-avatar';frame.setAttribute('aria-hidden','true');
  var image=document.createElement('img');image.className='tz-nav-cart-avatar';image.alt='';image.width=image.height=40;image.decoding='async';image.draggable=false;image.src=placeholder;frame.replaceChildren(image);
  account.classList.add('tz-header-auth-account');account.dataset.avatarSkin=nick;account.dataset.avatarRenderer='head-flat-v1';account.dataset.avatarStatus='loading';
  function show(loaded){if(account.dataset.avatarSkin!==nick || !image.isConnected)return;if(loaded){image.src=loaded.src;account.dataset.avatarStatus='ready';}else account.dataset.avatarStatus='fallback';}
  if(window.thunderSkins)window.thunderSkins.load(nick,{kind:'avatar',nativeURL:headURL}).then(show);
  else{var sources=[headURL,'https://minotar.net/avatar/'+encodeURIComponent(identity)+'/80'],at=0;function next(){if(at===sources.length){show(null);return;}var candidate=new Image(),done=false,timer;function fail(){if(done)return;done=true;clearTimeout(timer);candidate.onload=candidate.onerror=null;next();}candidate.onload=function(){if(done)return;done=true;clearTimeout(timer);show(candidate);};candidate.onerror=fail;timer=setTimeout(fail,2500);candidate.src=sources[at++];}next();}
 }
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',initialize,{once:true});else initialize();
 document.addEventListener('thunder:basket-updated',initialize);
 window.thunderAccountAvatarDebug=function(){return Array.from(document.querySelectorAll('#tz-main-header .tz-header-account-control')).map(function(account){var image=account.querySelector('img');return {user:account.dataset.avatarSkin || '',renderer:account.dataset.avatarRenderer || 'native',status:account.dataset.avatarStatus || 'native',imageURL:image && image.src};});};
})();
