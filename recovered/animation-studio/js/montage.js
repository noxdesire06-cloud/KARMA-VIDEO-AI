(function(root){
'use strict';
const maximum = 96;

function initial(count, frames){
    if(!Number.isInteger(count)||!Number.isInteger(frames)||count<1||frames<count||frames>maximum)
        throw RangeError('Durée du montage invalide.');
    return Array.from({length:count},(_,index)=>({
        index, hold:Math.floor((index+1)*frames/count)-Math.floor(index*frames/count)
    }));
}

function length(cuts){
    return cuts.reduce((sum,cut)=>sum+cut.hold,0);
}

function valid(cuts,count){
    if(!Array.isArray(cuts)||cuts.length!==count)return false;
    const seen=new Set();
    for(const cut of cuts){
        if(!cut||!Number.isInteger(cut.index)||cut.index<0||cut.index>=count||seen.has(cut.index)||
            !Number.isInteger(cut.hold)||cut.hold<1||cut.hold>maximum)return false;
        seen.add(cut.index);
    }
    return length(cuts)<=maximum;
}

function expand(cuts,frames){
    if(!valid(cuts,frames.length))throw RangeError('Montage invalide.');
    return cuts.flatMap(cut=>Array(cut.hold).fill(frames[cut.index]));
}

const api={maximum,initial,length,valid,expand};
if(typeof module!=='undefined'&&module.exports)module.exports=api;
root.KarmaMontage=api;
})(typeof globalThis!=='undefined'?globalThis:this);
