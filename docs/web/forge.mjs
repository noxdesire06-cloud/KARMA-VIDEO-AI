// Forge Engine v1 by Laurent Vo Anh. See FORGE-NOTICE.txt.
function rnd(a){return a[Math.floor(Math.random()*a.length)]}
function layerValue(pack,layer){
  if(!pack.layers||!pack.layers[layer]||!pack.layers[layer].length)return'';
  return rnd(pack.layers[layer]);
}
export function buildPromptFromSteps(pack,steps,ctx){
  /* ctx = {style, userText, srcURL, index} */
  var parts=[];
  steps.forEach(function(stp){
    if(stp.use){
      var b=pack.blocks&&pack.blocks[stp.use];
      if(b)parts.push(b.replace(/\{\{(USER|STYLE)\}\}/g,(_,name)=>name==='USER'?ctx.userText||'':ctx.style?.name||''));
    }else if(stp.style&&ctx.style){
      parts.push('ART STYLE: '+ctx.style.prompt+'.');
    }else if(stp.layer){
      var v=layerValue(pack,stp.layer);
      if(v)parts.push(String(stp.label||stp.layer).toUpperCase()+': '+v+'.');
    }else if(stp.text){
      parts.push(stp.text.replace(/\{\{USER\}\}/g,()=>ctx.userText||''));
    }
  });
  return parts.join(' ');
}
