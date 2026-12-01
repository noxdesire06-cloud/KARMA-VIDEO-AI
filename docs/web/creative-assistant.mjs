const el=id=>document.getElementById(id);
const ideas={
 'Photo vers vidéo':'Le personnage se redresse naturellement, observe son environnement puis commence à danser avec des mouvements fluides.',
 'Texte vers image':'Une scène cinématographique au crépuscule, lumière douce, composition expressive et détails naturels.',
 'Transition entre images':'Créer une transition progressive et cohérente entre les deux références, en conservant les éléments reconnaissables.',
 'Références multiples':'Composer une nouvelle scène cohérente à partir des références, en conservant les traits distinctifs des personnages.',
 'Storyboard':'Raconter une courte histoire avec une découverte, une surprise et une conclusion visuelle.',
 'Clip musical':'Créer une progression visuelle énergique avec des mouvements et des changements de scène synchronisés au rythme.'
};
el('imagine-idea')?.addEventListener('click',()=>{el('prompt').value=ideas[el('mode').value]||ideas['Photo vers vidéo'];el('prompt').dispatchEvent(new Event('input',{bubbles:true}));el('status').textContent='Suggestion locale prédéfinie : adapte-la librement.';});
function promptText(){return (!el('handoff').hidden && el('prepared').textContent.trim()) || el('prompt').value.trim();}
async function copy(){const value=promptText();if(!value)return;if(window.KarmaClipboard){window.KarmaClipboard.copy(value);return;}await navigator.clipboard.writeText(value);}
el('copy-idea')?.addEventListener('click',()=>copy().catch(()=>{el('status').textContent='Copie indisponible : sélectionne le texte.';}));
el('share-idea')?.addEventListener('click',async()=>{const text=promptText();if(!text)return;try{if(window.KarmaClipboard?.share){window.KarmaClipboard.share(text);}else if(navigator.share){await navigator.share({text});}else{await copy();el('status').textContent='Prompt copié ; transfert manuel disponible.';}}catch(e){if(e.name!=='AbortError')el('status').textContent='Transfert indisponible.';}});

el('prompt')?.addEventListener('input',()=>{el('handoff').hidden=true;});
el('mode')?.addEventListener('change',()=>{el('handoff').hidden=true;});
