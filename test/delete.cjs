const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const b=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const temp=path.resolve(process.argv[2]||'scratch'),base='https://shiguang.invalid/',errors=[];
 const page=await b.newPage({isMobile:true,hasTouch:true,viewport:{width:360,height:720}});
 try{
  page.on('pageerror',e=>errors.push(e.message));page.setDefaultTimeout(3600);
  await page.addInitScript(()=>{
   window.calls=[];window.failing=false;
   const hidden=location.search.includes('private');
   window.db={folders:['其它','旅行'],orders:[['旅行',[3,1,2]]],items:Array.from({length:6},(_,i)=>({
    id:i+1,name:i===0?'<风景>.jpg':i===4?'短片.mp4':'图片'+i+'.jpg',liked:i<3,trash:false,size:23456+i,
    type:i===4?'视频':'图片',albums:i===0?['旅行','其它']:i<3?['旅行']:[],time:Date.now()-i*600000,tags:['春天']
   }))};
   window.Phone={
    options:()=>JSON.stringify({columns:3,dark:hidden,privateView:hidden}),
    snapshot:()=>JSON.stringify(db),update:(op,path,json)=>{
     const ids=JSON.parse(json);calls.push([op,path,ids]);
     if(failing){window.failing=false;setTimeout(()=>complete('测试错误',true),35);return}
     if(!['trash','restore','remove'].includes(op))throw Error('unexpected operation '+op);
     for(const it of db.items)if(ids.includes(it.id)){
      if(op==='remove')it.albums=it.albums.filter(f=>f!==path);
      else it.trash=op==='trash';
     }
     setTimeout(()=>complete('已保存'),45);
    }
   };
  });
  await page.route(base+'**',r=>new URL(r.request().url()).pathname==='/'?
    r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html;charset=utf-8'}):
    r.fulfill({path:path.join(temp,'boat.jpg'),contentType:'image/jpeg'}));
  const btn=act=>page.locator('[data-go="'+act+'"]').last(),tap=act=>btn(act).tap();
  const wait=()=>page.waitForFunction(()=>!busy&&removal===null);
  const remove=async()=>{await tap('deleteItem');await tap('confirmTrash');await wait()};
  const focus=()=>page.evaluate(()=>viewId);
  const state=()=>page.evaluate(()=>db.items.filter(it=>it.trash).map(it=>it.id));
  await page.goto(base);
  await tap('open:1');
  await page.locator('.view>img').tap();await page.waitForSelector('.viewer.immersive');
  assert(!await btn('deleteItem').isVisible());
  await page.locator('.view>img').tap();await page.waitForSelector('.viewer:not(.immersive)');
  await tap('deleteItem');
  assert.equal(await page.locator('#removeShade small').textContent(),'<风景>.jpg');
  assert.equal(await btn('justUnfile').count(),0);
  await page.keyboard.press('ArrowRight');assert.equal(await focus(),1);
  await page.evaluate(()=>goBack());assert.equal(await focus(),1);
  await tap('deleteItem');await tap('cancelRemoval');assert.equal(await focus(),1);
  assert.equal(await page.evaluate(()=>calls.length),0);
  await page.evaluate(()=>window.failing=true);await remove();assert.equal(await focus(),1);assert.deepEqual(await state(),[]);
  await remove();assert.equal(await focus(),2);assert.deepEqual(await state(),[1]);
  await tap('close');await tap('settings');await tap('safety');await tap('trash');await tap('open:1');
  assert.equal(await btn('deleteItem').count(),0);assert.equal(await btn('purge').count(),0);
  await tap('recover');await wait();assert.deepEqual(await state(),[]);
  assert.deepEqual(await page.evaluate(()=>find(1).albums),['旅行','其它']);
  console.log('Normal, immersive, escaped file name, back, cancel, failure, next and recycle-bin restore passed');
  await tap('albums');await tap('album:0');await tap('open:1');
  await tap('deleteItem');await tap('justUnfile');await wait();
  assert.equal(await focus(),2);assert.deepEqual(await page.evaluate(()=>find(1).albums),['其它']);assert.deepEqual(await state(),[]);
  await remove();assert.equal(await focus(),3);
  await remove();assert.equal(await focus(),null);assert.deepEqual(await state(),[2,3]);
  assert.equal(await page.evaluate(()=>shown().length),0);
  await tap('home');await tap('filter:视频');await tap('open:5');await remove();
  assert.equal(await focus(),null);assert.equal(await page.evaluate(()=>filter),'视频');
  await tap('filter:全部');await tap('select');await tap('open:1');await tap('open:4');
  await tap('deleteItem');assert.match(await page.locator('#removeTitle').textContent(),/2 项/);
  await tap('cancelRemoval');assert.equal(await page.evaluate(()=>sel.size),2);
  await remove();assert.deepEqual(await state(),[1,2,3,4,5]);
  assert.deepEqual(await page.evaluate(()=>calls[calls.length-1]),['trash','',[1,4]]);
  console.log('Folder-only removal, custom order, last item, filter, video detail and bulk delete passed');
  await page.reload();await tap('filter:未分类');await tap('quick');assert.equal(await focus(),4);
  await page.setViewportSize({width:740,height:354});
  assert(await btn('deleteItem').isVisible(),'landscape quick delete button');
  await remove();assert.equal(await focus(),5);await tap('endQuick');
  await page.setViewportSize({width:390,height:820});assert.deepEqual(await state(),[4]);
  await page.evaluate(()=>{groups=[[1,2]];reviewStart('similar')});
  await tap('open:1');await remove();assert.equal(await focus(),2);await tap('deleteItem');
  assert.equal(await page.locator('#removeShade').count(),0);assert.deepEqual(await state(),[1,4]);
  await page.reload();
  const issues=[];
  await page.evaluate(()=>{groups=[[1,2,3]];reviewStart('similar')});
  assert.deepEqual(await page.locator('.reviewGrid .thumb').evaluateAll(els=>els.map(x=>x.dataset.go)),['open:3','open:2','open:1']);
  await tap('open:3');await tap('next');
  if(await focus()!==2)issues.push('opened out of visible order');
  await tap('close');await tap('open:2');await remove();
  if(await focus()!==1)issues.push('jumped to wrong neighbor after removal');
  await tap('close');await tap('mark:3');await tap('reviewTrash');
  await page.evaluate(()=>window.failing=true);await tap('reviewYes');await wait();
  if(!await page.evaluate(()=>review==='similar'&&marked.has(3)))issues.push('selection lost on failed review removal');
  assert.deepEqual(issues,[]);
  assert.deepEqual(await state(),[2]);
  await tap('mark:1');
  assert.deepEqual(await page.evaluate(()=>Array.from(marked)),[3]);
  await page.evaluate(()=>offerShare(42,1));
  assert.equal(await page.locator('#target').count(),0);
  await tap('reviewTrash');await tap('reviewYes');await wait();
  await page.waitForSelector('#target',{timeout:2500});
  assert.deepEqual(await state(),[2,3]);assert.equal(await page.evaluate(()=>review),'');
  console.log('Similar-photo grid, next, delete neighbor, failed batch retry and last-copy guard passed');
  await page.setViewportSize({width:320,height:570});await page.goto(base+'?private');
  await tap('open:1');assert(await page.locator('.viewActions').evaluate(el=>el.scrollWidth===el.clientWidth));
  await tap('deleteItem');assert.equal(await btn('justUnfile').count(),0);
  assert.match(await btn('confirmTrash').innerText(),/隐私回收站/);await tap('confirmTrash');await wait();
  assert.equal(await focus(),2);await tap('close');await tap('trash');await tap('open:1');await tap('recover');await wait();
  assert.deepEqual(await state(),[]);assert.deepEqual(errors,[]);
  console.log('Quick filing, last similar-photo guard, narrow screen, private deletion and recovery passed');
  await page.evaluate(()=>{db.items[0].trash=true;db.items[1].trash=true;reload();refresh();window.failing=true});
  const binIssues=[];
  await tap('open:1');await tap('recover');await wait();
  if((await focus())!==1)binIssues.push('failed single restore closed the photo');else await tap('close');
  await tap('select');await tap('all');await page.evaluate(()=>window.failing=true);await tap('recover');await wait();
  if(!await page.evaluate(()=>choosing&&sel.has(1)&&sel.has(2)))binIssues.push('failed bulk restore erased the selection');
  assert.deepEqual(binIssues,[]);
  await page.evaluate(()=>{
   const update=Phone.update;
   Phone.update=()=>{Phone.update=update;db.items[0].trash=false;setTimeout(()=>complete('已恢复 1 项，1 项仍在回收站',true),20)};
  });
  await tap('recover');await wait();
  assert.deepEqual(await page.evaluate(()=>[choosing,...sel]),[true,2]);
  await tap('recover');await wait();assert.deepEqual(await state(),[]);
  assert.deepEqual(await page.evaluate(()=>calls[calls.length-1]),['restore','',[2]]);
  console.log('Single and bulk restore failure, retained selection and retry passed');
  await page.evaluate(()=>{
   db.items[0].trash=true;db.items[1].trash=true;reload();refresh();
   const update=Phone.update;
   Phone.update=(op,path,json)=>{
    if(op!=='purge')return update(op,path,json);
    calls.push([op,path,JSON.parse(json)]);
    db.items=db.items.filter(it=>it.id!==1);
    setTimeout(()=>complete('操作未完成。有 1 项未能删除，已保留在回收站中，请重试',true),20);
   };
  });
  await tap('select');await tap('all');await tap('purge');await tap('close');
  assert.deepEqual(await state(),[1,2]);await tap('purge');await tap('purgeYes');await wait();
  assert.deepEqual(await state(),[2]);
  assert.match(await page.locator('#notice').innerText(),/未能删除/);
  await tap('open:2');await tap('recover');await wait();assert.deepEqual(await state(),[]);
  assert.deepEqual(errors,[]);
  console.log('Private purge confirmation, cancellation, partial failure and recovery passed');
 }catch(e){
  console.error(await page.evaluate(()=>document.body.innerText.slice(-260)));
  await page.screenshot({path:path.join(temp,'delete-failure.png')});throw e;
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
