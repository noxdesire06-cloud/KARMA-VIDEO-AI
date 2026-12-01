(function(root){
'use strict';

function selectedBox(start,end){
    const round=value=>Math.round(Math.max(0,Math.min(1,value))*10000)/10000;
    const box=[Math.min(start[0],end[0]),Math.min(start[1],end[1]),
        Math.max(start[0],end[0]),Math.max(start[1],end[1])].map(round);
    return box[2]-box[0]>=.04&&box[3]-box[1]>=.04?box:null;
}

async function edit(bridge, options, pause=()=>new Promise(resolve=>setTimeout(resolve,500))){
    const {reference,mask,prompt,seed,steps,strength}=options;
    const id=bridge.start(reference,JSON.stringify(mask),prompt,seed,steps,strength);
    return result(bridge,id,pause);
}

async function result(bridge,id,pause){
    if(!id)throw Error('Le moteur local est indisponible.');
    let response=JSON.parse(bridge.result(id));
    while(response.running){
        await pause();
        response=JSON.parse(bridge.result(id));
    }
    if(response.error)throw Error(response.error);
    if(typeof response.image!=='string')throw Error('Le moteur local n’a renvoyé aucune image.');
    return {image:response.image};
}

function generate(bridge, options, pause=()=>new Promise(resolve=>setTimeout(resolve,500))){
    return result(bridge,bridge.startText(options.prompt,options.seed),pause);
}

const api={selectedBox,edit,generate};
if(typeof module!=='undefined'&&module.exports)module.exports=api;
root.KarmaOnDevice=api;
})(typeof globalThis!=='undefined'?globalThis:this);
