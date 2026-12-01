const assert=require('node:assert/strict');
const director=require('../js/photo-director.js');
const montage=require('../js/montage.js');

for(const count of [8,48,96]){
 const scenes=director.build("Ils se mettent à bouger et faire les étonnés et des cornes de diable leur poussent sur la tête.",count);
 assert.deepEqual(scenes.map(scene=>scene.label),['mouvement','surprise','apparition des cornes']);
 for(let slot=0;slot<count;slot++)assert.ok(director.sceneAt(scenes,slot));
 const order=director.order(count);
 assert.equal(new Set(order).size,count);
 assert.deepEqual(order.slice(0,3),[0,Math.floor((count-1)/2),count-1]);
 assert.match(director.prompt(scenes,order[2],'cartoon'),/^wide shot, entire subject.*short curved horns.*completed pose/);
 const cuts=director.cuts(scenes,order,Math.max(48,count));
 assert.ok(montage.valid(cuts,count));
 assert.equal(montage.length(cuts),Math.max(48,count));
 assert.deepEqual(cuts.map(cut=>order[cut.index]),Array.from({length:count},(_,i)=>i));
}
assert.deepEqual(director.build('  ',8),[]);
const long=Array.from({length:10},(_,i)=>'Action '+(i+1)).join(' puis ');
assert.match(director.build(long,8).at(-1).text,/Action 10/);
assert.match(director.prompt(director.build('Le dragon brille.',8),4,'manga'),/Le dragon brille/);
const bird=director.build("L’oiseau se tourne, puis lève son aile, enfin replie son aile.",8);
assert.match(director.prompt(bird,3,'cartoon'),/^wide shot, entire bird from the reference, the bird lifts one wing/);
console.log('PASS: local scene planning retains actions, samples timeline endpoints and assembles ordered cuts');
