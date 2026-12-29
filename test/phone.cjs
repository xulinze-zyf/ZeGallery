const {chromium}=require('playwright'),fs=require('fs'),assert=require('assert/strict'),path=require('path');
(async()=>{
const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||"C:/Program Files/Google/Chrome/Application/chrome.exe"});
try{
const temp=path.resolve(process.argv[2]||'work');
const p=await browser.newPage({viewport:{width:390,height:805},hasTouch:true});p.setDefaultTimeout(2800);
let errs=[];p.on('pageerror',e=>errs.push(e.message));
await p.addInitScript(()=>{
 const db={items:[],folders:[],covers:[]};let lan={};
 const done=()=>setTimeout(()=>complete('已保存'),10);
 window.Phone={
  moveSize:()=>0,stopMove:()=>{},ready:()=>{},
  migrate:(send,code)=>{if(send)migrationEvent('qr','SG2:192.168.1.2:12563:0123456789ABCDEF0123456789ABCDEF',0,1,9000,'');else migrationEvent('waiting','123456',0,0,0,'')},
  confirmMove:()=>migrationEvent('sending','1 / 1 项',70,1,9000,''),
  scan:()=>scanned('SG2:192.168.1.2:12563:0123456789ABCDEF0123456789ABCDEF'),
  accept:(id,f,ok)=>{if(!ok)return;if(f&&!db.folders.includes(f))db.folders.push(f);db.items.push({id:2,name:'新照片.jpg',time:Date.now(),size:321,type:'图片',trash:false,liked:false,albums:f?[f]:[]});done()},
  rename:(before,next)=>{db.folders=db.folders.map(x=>x===before?next:x);db.items.forEach(it=>it.albums=it.albums.map(x=>x===before?next:x));done()},
  snapshot:()=>JSON.stringify(db),status:()=>JSON.stringify(lan),
  annotate:(ids,mode,raw,note,f,cover)=>{
   for(const it of db.items.filter(t=>JSON.parse(ids).includes(t.id))){
    const set=new Set(mode==='set'?[]:it.tags||[]);
    for(const t of raw.split(' ').filter(Boolean))if(mode==='remove')set.delete(t);else set.add(t);
    it.tags=[...set];if(mode==='set')it.note=note;
    if(f&&cover)db.covers.push([f,it.id]);
   }
   done();
  },
  start:(f,share)=>{lan={url:'http://192.168.1.23:8765',code:'02823661',count:0,paired:false,share};setTimeout(()=>syncLan(),0)},
  stop:()=>{lan={}},choose:(f)=>{db.items.push({id:1,name:'小船.jpg',time:Date.now(),size:123,type:'图片',trash:false,liked:false,albums:f?[f]:[]});done()},
  update:(op,f,ids)=>{
   if((op==='add'||op==='make')&&!db.folders.includes(f))db.folders.push(f);
   for(const it of db.items.filter(t=>JSON.parse(ids).includes(t.id))){
    if(op==='add')it.albums.push(f);
    if(op==='love')it.liked=true;
    if(op==='restore')it.trash=false;
    if(op==='trash')it.trash=true;
   }
   done();
  }
 };
});
await p.route('https://shiguang.invalid/**',r=>r.request().url().endsWith('.invalid/')?r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):r.fulfill({path:path.join(temp,'boat.jpg'),contentType:'image/jpeg'}));
await p.goto('https://shiguang.invalid/');
const click=key=>p.locator('[data-go="'+key+'"]').last().click();
await p.waitForSelector('[data-go="choosemedia"]');
await p.screenshot({path:path.join(temp,'empty.png')});
await click('import');await p.screenshot({path:path.join(temp,'menu.png')});await click('computer');await click('connect');await p.waitForSelector('.number');
await p.screenshot({path:path.join(temp,'session.png')});
assert.equal(await p.locator('.number').innerText(),'0282 3661');
await click('close');await click('choosemedia');await click('open:1');await click('like');
await p.waitForSelector('#love.liked');await click('assign');await click('new');await p.fill('#title','旅途照片');await p.click('.sheet .primary');await p.waitForFunction(()=>!busy);
const onPhoto=id=>p.evaluate(id=>viewId===id&&!document.querySelector('.sheet')&&document.querySelector('.viewer:not([inert]) .view img.normal')?.getAttribute('src')==='/photo/'+id,id);
assert(await onPhoto(1),'creating and joining a folder closed the photo');
assert(await p.evaluate(()=>find(1).albums.includes('旅途照片')));
await click('close');
await click('albums');await click('album:0');await click('select');await click('all');await click('more');await click('recycle');await click('confirmTrash');
await p.waitForSelector('[data-go="addexisting"]');await click('home');await click('settings');await click('safety');await click('trash');await click('open:1');await click('recover');await p.waitForSelector('text=回收站为空');
await click('home');await click('search');await p.fill('#keyword','旅途');assert.equal(await p.locator('.grid .thumb').count(),1);
await click('endsearch');await p.setViewportSize({width:320,height:600});await click('import');await click('computer');await p.check('#share');await click('connect');await p.waitForSelector('.number');
assert.equal(await p.evaluate(()=>JSON.parse(Phone.status()).share),true);
await click('close');await click('settings');await click('migration');await p.waitForSelector('[data-go=outbound]');
await p.screenshot({path:path.join(temp,'move-menu.png')});await click('outbound');
await p.waitForSelector('.ticket',{state:'attached'});await p.evaluate(()=>migrationEvent('approve','123456',0,1,9000,''));
await click('approve');await p.waitForSelector('progress.movebar');
await p.evaluate(()=>migrationEvent('sent','已完成',100,1,9000,''));await click('home');
await click('settings');await click('migration');await click('inbound');await click('scan');
assert.equal(await p.locator('.confirmcode').textContent(),'123456');
await p.evaluate(()=>migrationEvent('receiving','1 / 1 项',89,1,9000,''));
await p.evaluate(()=>migrationEvent('received','测试',100,1,9000,''));await click('home');
await p.evaluate(()=>offerShare(11,1));await p.selectOption('#target','create');await p.fill('#newName','新画册');await click('saveShare');
await p.waitForSelector('[data-go="open:2"]');await click('albums');await click('album:0');await click('manageAlbum');await click('rename');
await p.fill('#editedName','改名后');
await p.evaluate(()=>{const original=Phone.rename;Phone.rename=()=>{Phone.rename=original;setTimeout(()=>complete('模拟写入失败',true),20)}});
await p.click('#renameAlbum button');await p.waitForFunction(()=>!busy);
assert(await p.evaluate(()=>document.querySelector('#editedName')?.value==='改名后'),'rename lost after save failure');
await p.click('#renameAlbum button');await p.waitForSelector('text=改名后');
await click('home');await click('open:2');const full=p.locator('.view > img.normal');await full.waitFor();
await full.dblclick();assert.match(await full.evaluate(e=>e.style.transform),/scale\(2\.5\)/);
await click('close');await p.setViewportSize({width:390,height:805});await p.evaluate(()=>offerShare(12,1));
await p.screenshot({path:path.join(temp,'incoming.png')});await click('close');
assert.equal(await p.locator('.grid .thumb').count(),2);
await click('albums');await click('album:0');await click('import');await click('sub');
await p.fill('#title','待保存');await p.selectOption('#parentName','');
await p.evaluate(()=>{const update=Phone.update;Phone.update=()=>{Phone.update=update;setTimeout(()=>complete('模拟空间不足',true),15)}});
await p.click('#create .primary');await p.waitForFunction(()=>!busy);
assert.equal(await p.inputValue('#title'),'待保存');await click('close');
assert.equal(await p.evaluate(()=>folderPath()),'改名后','cancel after write failure switched the active folder');
await click('import');await click('sub');await p.fill('#title','夏天');await p.click('#create .primary');await p.waitForSelector('.branch');
await p.click('.branch .album');await click('addexisting');await click('open:1');
const failNextUpdate=()=>p.evaluate(()=>{
 const update=Phone.update;
 Phone.update=()=>{Phone.update=update;setTimeout(()=>complete('模拟写入失败',true),15)};
});
const putIssues=[];
await failNextUpdate();await click('assign');await p.waitForFunction(()=>!busy);
if(!await p.evaluate(()=>choosing&&sel.has(1)&&albums[destination]?.name==='改名后/夏天')){
 putIssues.push('adding from a folder lost the selection and destination on failure');
 await click('addexisting');await click('open:1');
}
await click('assign');await p.waitForSelector('.childTitle');
await p.waitForFunction(()=>!busy);
assert.equal(await p.evaluate(()=>folderPath()),'改名后/夏天');
await click('open:1');await click('details');
await p.fill('#tagField','旅行，海边 旅行');await p.fill('#noteField','蓝色的帆船 <img src="bad">');await p.check('#editCover');
await p.screenshot({path:path.join(temp,'metadata.png')});await p.click('#saveLabels');await p.waitForFunction(()=>!busy&&!document.querySelector('#annotate'));await p.waitForSelector('.viewer .noteSummary');
assert.equal(await p.locator('.viewer .noteSummary').textContent(),'#旅行  #海边 · 蓝色的帆船 <img src="bad">');
assert.equal(await p.locator('img[src=bad]').count(),0);
assert.equal(await p.evaluate(()=>JSON.parse(Phone.snapshot()).covers[0][1]),1);
await click('close');await click('back');await p.waitForSelector('.branch');
await click('search');await p.fill('#keyword','蓝色 帆船');assert.equal(await p.locator('.grid .thumb').count(),1);
await click('tagPicker');await p.locator('#tagOptions .pill').first().click();await click('applyTags');
assert.equal(await p.locator('.grid .thumb').count(),1);
await click('endsearch');await click('home');await click('select');await click('all');await click('more');await click('labelMany');
await p.fill('#tagField','素材');await p.click('#saveLabels');await p.waitForSelector('[data-go=search]');
await click('search');await p.fill('#keyword','素材');assert.equal(await p.locator('.grid .thumb').count(),2);
await click('endsearch');await click('select');await click('all');await click('more');await click('labelMany');
await click('labelMode:remove');await p.fill('#tagField','素材');await p.click('#saveLabels');await p.waitForSelector('[data-go=search]');
await click('search');await p.fill('#keyword','素材');assert.equal(await p.locator('.grid .thumb').count(),0);
await p.fill('#keyword','蓝色');assert.equal(await p.locator('.grid .thumb').count(),1);
await click('endsearch');await click('filter:未分类');await p.waitForSelector('text=都已分好类');
console.log('Nested folders, custom cover, tag filtering, note escaping, bulk add/remove and unfiled passed');
const issues=[];
await click('home');
await p.evaluate(()=>{Phone.options=()=>JSON.stringify({columns:3,version:'9.8.7'})});
await click('settings');if(!(await p.locator('.settings').innerText()).includes('9.8.7'))issues.push('stale installed version');
await click('close');await click('settings');await click('migration');
if((await p.locator('.sheet').innerText()).includes('拾光 1.6'))issues.push('obsolete migration instructions');
await click('close');await click('open:1');await click('details');
await p.fill('#noteField','离线时写的备注');await p.fill('#tagField','待整理');
await p.evaluate(()=>{
 const save=Phone.annotate;
 Phone.annotate=()=>{Phone.annotate=save;setTimeout(()=>complete('操作未完成。空间不足',true),20)};
});
await p.click('#saveLabels');await p.waitForFunction(()=>!busy);
if(!(await p.evaluate(()=>document.querySelector('#noteField')?.value==='离线时写的备注'&&document.querySelector('#tagField')?.value==='待整理'))){
 issues.push('failed save discarded edit');await click('details');await p.fill('#noteField','离线时写的备注');
}
await p.evaluate(()=>offerShare(19,1));await p.waitForTimeout(510);
if(!await p.locator('#annotate').isVisible())issues.push('incoming share discarded edit');
else{
 await p.click('#saveLabels');await p.waitForFunction(()=>!busy);
 await p.waitForSelector('#target');
 assert.equal(await p.evaluate(()=>find(1).note),'离线时写的备注');
}
await click('close');
assert.deepEqual(issues,[]);
console.log('Version, migration prompt, edit after save failure, queued share and retry passed');
await click('select');await click('all');await click('assign');
const folder=await p.evaluate(()=>folderIds.get('旅途照片'));
await failNextUpdate();await click('put:'+folder);await p.waitForFunction(()=>!busy);
if(!await p.evaluate(()=>choosing&&sel.size===2&&!!document.querySelector('[data-go^="put:"]'))){
 putIssues.push('adding from a gallery lost batch marks on failure');
 await click('select');await click('all');await click('assign');
}
await click('put:'+folder);await p.waitForFunction(()=>!busy);
assert(await p.evaluate(()=>items.every(it=>it.albums.filter(path=>path==='旅途照片').length===1)));
await click('open:2');await click('assign');
const singleFolder=await p.evaluate(()=>folderIds.get('改名后/夏天'));
await failNextUpdate();await click('put:'+singleFolder);await p.waitForFunction(()=>!busy);
if(!await p.evaluate(()=>viewId===2&&!!document.querySelector('[data-go^="put:"]')))putIssues.push('viewer lost target on failed save');
else{await click('close');assert.equal(await p.evaluate(()=>viewId),2);await click('close')}
assert.deepEqual(putIssues,[]);
await click('open:2');await full.dblclick();
const originalZoom=await full.evaluate(e=>e.style.transform);
assert.match(originalZoom,/scale\(2\.5\)/);
await click('assign');await failNextUpdate();await click('put:'+singleFolder);await p.waitForFunction(()=>!busy);
assert(await p.locator('.sheet').isVisible());
await click('put:'+singleFolder);await p.waitForFunction(()=>!busy);
assert(await onPhoto(2),'joining an existing folder closed the photo');
assert.equal(await full.evaluate(e=>e.style.transform),originalZoom);
assert(await p.evaluate(()=>find(2).albums.includes('改名后/夏天')));
await click('assign');assert.equal(await p.locator('[data-go="put:'+singleFolder+'"] .done').textContent(),'已加入');
await click('put:'+singleFolder);await p.waitForFunction(()=>!busy);
assert(await onPhoto(2));assert.equal(await p.evaluate(()=>find(2).albums.filter(f=>f==='改名后/夏天').length),1);
await click('assign');await click('new');await p.fill('#title','沿途');
await p.keyboard.press('ArrowLeft');assert.equal(await p.inputValue('#title'),'沿途');
await failNextUpdate();await p.click('#create .primary');await p.waitForFunction(()=>!busy);
assert.equal(await p.inputValue('#title'),'沿途');
await p.click('#create .primary');await p.waitForFunction(()=>!busy);
assert(await onPhoto(2));assert.equal(await full.evaluate(e=>e.style.transform),originalZoom);
assert(await p.evaluate(()=>find(2).albums.includes('沿途')));
await click('next');assert(await onPhoto(1));await click('prev');assert(await onPhoto(2));
await p.evaluate(()=>goBack());assert.equal(await p.locator('.viewer').count(),0);
console.log('Viewer stays on the same zoomed image after filing, retry, duplicate and new folder. Navigation and back passed');
console.log('Adding from an album, bulk gallery filing and viewer filing kept targets after failure, retry and back passed');
const searchIssues=[];
await click('search');await p.fill('#keyword','jpg');
await click('tagPicker');await click('wantFilter:视频');await click('close');
if(!await p.evaluate(()=>filter==='全部'&&shown().length===2))searchIssues.push('dismissed video filter applied');
await click('clearFilters');await click('tagPicker');await click('wantTag:0');
await p.evaluate(()=>goBack());
if(await p.evaluate(()=>selectedTags.size))searchIssues.push('back applied unconfirmed tag');
await click('endsearch');await click('search');await click('tagPicker');await click('wantTag:0');await click('applyTags');
assert.equal(await p.evaluate(()=>shown().length),1);
await click('tagPicker');await click('cleanTags');await click('close');
if(!await p.evaluate(()=>selectedTags.size===1&&shown().length===1))searchIssues.push('close cleared active tag');
await click('endsearch');await click('search');await p.fill('#keyword','不存在的照片');
await click('import');await click('new');await p.fill('#title','待办合集');await p.click('#create .primary');
await p.waitForFunction(()=>!busy);
if(await p.evaluate(()=>search||!!document.querySelector('#keyword')||tab!=='albums'||album!==-1))searchIssues.push('search bar left on folder list');
assert(await p.evaluate(()=>folderIds.has('待办合集')));
await click('home');await click('albums');
await click('album:'+await p.evaluate(()=>folderIds.get('改名后')));
await p.click('.branch .album');await p.keyboard.press('Escape');
if(await p.evaluate(()=>folderPath()!=='改名后'))searchIssues.push('Escape skipped parent folder');
assert.deepEqual(searchIssues,[]);
console.log('Filter cancel, apply, clear, folder creation from search and one-level keyboard back passed');
await p.evaluate(()=>{
 const entries=Array.from({length:1500},(_,i)=>({id:i+1,name:'大相册 '+i+'.jpg',time:Date.now(),trash:false,type:'图片',albums:[],size:i,liked:false}));
 Phone.snapshot=()=>JSON.stringify({items:entries,folders:[]});
 reload();route('home');
});
await p.waitForSelector('[data-go="open:1500"]');assert((await p.locator('.grid .thumb').count())<150);
await p.evaluate(()=>document.querySelector('#main').scrollTop=1000000);
await p.waitForSelector('[data-go="open:1"]');await p.waitForTimeout(120);
assert((await p.locator('.grid .thumb').count())<150);
await click('select');await click('all');await p.waitForSelector('text=已选 1500 项');
await click('cancel');await click('search');await p.fill('#keyword','大相册 1257.jpg');assert.equal(await p.locator('.grid .thumb').count(),1);
console.log('1500-item test: lazy thumbnails, bottom scroll, full selection and search passed');
await p.evaluate(()=>{
 const db={items:[1,2,3].map(id=>({id,name:id+'.jpg',time:id,trash:false,type:'图片',albums:[],size:1,liked:false})),folders:['旅行']};
 Phone.snapshot=()=>JSON.stringify(db);
 Phone.update=(op,f,ids)=>{
  for(const id of JSON.parse(ids)){
   const it=db.items.find(t=>t.id===id);
   if(op==='add')it.albums.push(f);
   if(op==='love')it.liked=true;
   if(op==='trash')it.trash=true;
  }
  setTimeout(()=>complete('成功'),15);
 };
 reload();route('home');
});
await click('filter:未分类');await click('open:2');await click('assign');await click('put:0');await p.waitForFunction(()=>!busy);
assert(await onPhoto(2));assert.equal(await p.locator('.viewer > .line span').first().textContent(),'2 / 3');
await click('next');assert(await onPhoto(1));await click('prev');assert(await onPhoto(2));
await click('like');await p.waitForSelector('#love.liked');assert(await onPhoto(2));
await click('close');assert.deepEqual(await p.evaluate(()=>shown().map(it=>it.id)),[3,1]);
await click('open:1');await click('next');assert(await onPhoto(3));
await click('assign');await click('put:0');await p.waitForFunction(()=>!busy);
assert(await onPhoto(3));await click('deleteItem');await click('confirmTrash');await p.waitForFunction(()=>!busy);
assert(await onPhoto(1));await click('assign');await click('put:0');await p.waitForFunction(()=>!busy);
assert(await onPhoto(1));await p.evaluate(()=>goBack());await p.waitForSelector('text=都已分好类');
console.log('Unfiled photo keeps position while browsing, deletion advances, back shows the updated filtered grid');
await p.evaluate(()=>{
 const db=JSON.parse(Phone.snapshot());
 for(const it of db.items){it.albums=[];it.trash=false}
 Phone.snapshot=()=>JSON.stringify(db);
 Phone.update=(op,name,keys)=>{
  for(const id of JSON.parse(keys)){
   const it=db.items.find(row=>row.id===id);
   if(op==='add')it.albums.push(name);
   if(op==='trash')it.trash=true;
  }
  setTimeout(()=>complete('成功'),10);
 };
 reload();route('home');
});
await click('filter:未分类');await click('open:2');await click('assign');await click('put:0');await p.waitForFunction(()=>!busy);
await click('prev');assert(await onPhoto(3));
await click('deleteItem');await click('confirmTrash');await p.waitForFunction(()=>!busy);
assert(await onPhoto(2),'deleting the current photo skipped the just-filed neighbor or closed the viewer');
await click('next');assert(await onPhoto(1));await click('close');
assert.deepEqual(await p.evaluate(()=>shown().map(it=>it.id)),[1]);
console.log('Deletion while filing preserved the current viewer sequence and updated the grid on exit');
await p.evaluate(()=>{
 window.shareCalls=[];
 Phone.accept=(id,name,ok)=>shareCalls.push([id,name,ok]);
});
for(const [id,name] of [[41,'旅行'],[42,'..'],[43,'坏:名称'],[44,'相册//子目录']]){
 await p.evaluate(id=>offerShare(id,1),id);await p.selectOption('#target','create');await p.fill('#newName',name);await click('saveShare');
 if(await p.locator('#newName').isVisible())await click('close');
}
assert.deepEqual(await p.evaluate(()=>shareCalls.filter(x=>x[2])),[],'shared files accepted an ambiguous or invalid new folder');
await p.evaluate(()=>offerShare(45,1));await p.selectOption('#target','create');await p.fill('#newName','旅行/新建');await click('saveShare');
assert.deepEqual(await p.evaluate(()=>shareCalls.at(-1)),[45,'旅行/新建',true]);
console.log('Share target rejects invalid paths and name collisions while preserving nested folders');
console.log('Phone transfer screens, send confirmation, inbound share, cancel, rename and zoom passed.');
for(const scope of ['common','private']){
 const file=path.join(temp,'pages-'+scope+'.json');
 if(!fs.existsSync(file))continue;
 const {pages,expected}=JSON.parse(fs.readFileSync(file,'utf8'));
 assert.ok(pages.length>2);
 const actual=await p.evaluate(pages=>{
  const old=Phone.snapshot,more=Phone.nextSnapshot;
  try{
   Phone.snapshot=Phone.nextSnapshot=()=>JSON.stringify(pages.shift());
   const merged=readLibrary();delete merged.more;
   if(pages.length)throw Error('stopped early');
   return merged;
  }finally{Phone.snapshot=old;Phone.nextSnapshot=more}
 },pages);
 assert.deepEqual(actual,expected);
 assert.equal(actual.items.length,scope==='private'?148:592);
 assert.ok(actual.items.every(it=>(it.id%5===0)===(scope==='private')));
 assert.equal(actual.pinned.length,740);
 console.log('Paged gallery '+scope+' matches one revision of names, notes, albums, pins, order and covers');
}
assert.deepEqual(errs,[]);
console.log('Phone WebView assets with test bridge passed: empty, LAN, code, close, select, restore, search, album, access opt-in.');
}finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
