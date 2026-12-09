/* El catálogo comienza directamente con Gasta y gana. Limpiar también cabeceras antiguas. */
(function(){
 function removeCatalogHeading(){if(document.querySelector('[data-market-root]'))document.querySelectorAll('.tz-catalog-heading').forEach(function(node){node.remove();});}
 window.thunderEnsureCatalogHeading=removeCatalogHeading;
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',removeCatalogHeading,{once:true});else removeCatalogHeading();
 document.addEventListener('thunder:catalog-updated',removeCatalogHeading);
})();
