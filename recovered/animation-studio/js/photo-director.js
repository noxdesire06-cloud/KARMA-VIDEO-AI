(function(root){
'use strict';

const cues=[
    [/cornes?.*(pouss|appar|tete)|(?:pouss|appar).*cornes?|horns?.*(?:grow|appear)/,'apparition des cornes','short curved horns emerge on top of the existing heads'],
    [/(lev|hauss|ouvr).*aile|aile.*(lev|hauss|ouvr)|rais.*wing/,'aile levée','lifts one wing above its back'],
    [/(baiss|repli|referm).*aile|aile.*(baiss|repli|referm)|lower.*wing/,'aile repliée','folds one wing against its body'],
    [/surpris|etonne|stupef|sursaut/,'surprise','a visibly startled expression and a slight recoil',1.25],
    [/salut|bonjour|wave/,'salut','an arm lifts and waves'],
    [/souri|rigol|eclate de rire|laugh|smil/,'sourire','the expression changes into a wide smile'],
    [/saute|sautent|bondit|bondissent|jump/,'saut','the body rises off the ground in a clear jumping pose',.85],
    [/court|courent|cours|sprint|\brun/,'course','a forward running stride with visible limb motion',.8],
    [/marche|avance|walk/,'marche','a clear step forward'],
    [/tourne|pivot|turn/,'rotation','turns sideways'],
    [/s.envole|s.envolent|decolle|envol|take flight/,'envol','the subject takes flight with wings open',.85],
    [/se pose|atterri|land/,'atterrissage','the subject descends and comes to rest',1.2],
    [/arrete|immobile|pause|still|holds? still/,'arrêt','the subject holds steady',1.6],
    [/regarde|look/,'regard','the head turns to look in the described direction'],
    [/se met.*boug|bouge|bougent|start moving/,'mouvement','the existing subject begins moving from its reference pose']
];
const namedSubjects=[
    [/\b(?:oiseau|bird)\b/iu,'bird'],[/\b(?:chat|cat)\b/iu,'cat'],
    [/\b(?:chien|dog)\b/iu,'dog'],[/\b(?:cheval|horse)\b/iu,'horse'],
    [/\b(?:lapin|rabbit)\b/iu,'rabbit'],[/\b(?:dragon)\b/iu,'dragon'],
    [/\b(?:robot)\b/iu,'robot']
];
function describe(clause){
    const normalized=clause.normalize('NFD').replace(/\p{Diacritic}/gu,'').toLowerCase();
    const match=cues.find(([pattern])=>pattern.test(normalized));
    return match?{label:match[1],cue:match[2],weight:typeof match[3]==='number'?match[3]:1}:{label:clause,cue:clause,weight:1};
}
function build(story,count){
    if(![8,48,96].includes(count))throw RangeError('Nombre de dessins invalide.');
    const clauses=String(story||'').trim().split(/[.!?;\n]+|,?\s*(?:puis|ensuite|enfin|avant de|après quoi|then|afterwards|finally)\b\s*/iu)
        .flatMap(group=>group.split(/\s+et\s+(?=(?:se |s’|s'|[ld][eaes]? |des |ils? |elles? |faire |faire les |saut|court|courent|lèv|lev|tourn|regard|souri|salu|appar|bond|baiss|repli))/iu))
        .map(value=>value.trim()).filter(Boolean);
    if(!clauses.length)return [];
    const subjects=namedSubjects.filter(([pattern])=>pattern.test(story));
    const subject=subjects.length===1?subjects[0][1]:'subject';
    // Keep every action, even when the compact board has fewer slots than the story.
    const groups=Array.from({length:Math.min(count,clauses.length)},()=>[]);
    clauses.forEach((clause,i)=>groups[Math.floor(i*groups.length/clauses.length)].push(clause));
    return groups.map((group,i)=>{
        const descriptions=group.map(describe);
        return {
            start:Math.floor(i*count/groups.length),end:Math.floor((i+1)*count/groups.length)-1,
            text:group.join(', puis '),label:descriptions.map(item=>item.label).join(' → '),subject,
            cue:descriptions.map(item=>item.cue).join(', then '),
            weight:descriptions.reduce((sum,item)=>sum+item.weight,0)/descriptions.length
        };
    });
}
function order(count){
    const preview=[0,Math.floor((count-1)/2),count-1];
    return preview.concat(Array.from({length:count},(_,i)=>i).filter(i=>!preview.includes(i)));
}
function sceneAt(scenes,slot){
    return scenes.find(scene=>slot>=scene.start&&slot<=scene.end);
}
function prompt(scenes,slot,style){
    const scene=sceneAt(scenes,slot);
    const progress=(slot-scene.start)/Math.max(1,scene.end-scene.start);
    const position=scene.start===scene.end?1:progress;
    const phase=position===0?'starting pose':position<.44?'movement begins':
        position<.78?'movement underway':'completed pose';
    const medium={cartoon:'cartoon illustration',manga:'manga drawing',bd:'comic illustration'}[style];
    const subject=scene.subject||'subject';
    const action=scene.cue.replace(/^(lifts|folds|turns)\b/, 'the '+subject+' $1');
    return ('wide shot, entire '+subject+' from the reference, '+action+', '+phase+', '+medium+
        '. Keep the original face, silhouette, colors and setting. Direction: '+scene.text).slice(0,460);
}
function cuts(scenes,slots,total){
    if(total<slots.length||total>96)throw RangeError('Durée du montage invalide.');
    const sorted=slots.map((slot,index)=>({slot,index})).sort((a,b)=>a.slot-b.slot);
    const weights=sorted.map(({slot})=>sceneAt(scenes,slot)?.weight||1);
    const denominator=weights.reduce((sum,weight)=>sum+weight,0);
    const free=total-slots.length;
    let accumulated=0,last=0;
    return sorted.map(({index},i)=>{
        accumulated+=weights[i];
        const allotted=i===sorted.length-1?free:Math.floor(free*accumulated/denominator);
        const hold=1+allotted-last;
        last=allotted;
        return {index,hold};
    });
}

const api={build,order,sceneAt,prompt,cuts};
if(typeof module!=='undefined'&&module.exports)module.exports=api;
root.KarmaPhotoDirector=api;
})(typeof globalThis!=='undefined'?globalThis:this);
