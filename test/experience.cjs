const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 try{
  const temp=path.resolve(process.argv[2]||'scratch'),errors=[];
  const page=await browser.newPage({isMobile:true,viewport:{width:390,height:806},hasTouch:true,timezoneId:'Asia/Shanghai'});
  page.setDefaultTimeout(3500);page.on('pageerror',e=>{errors.push(e.message);console.error(e.message)});
  await page.addInitScript(()=>{
   const now=Date.UTC(2026,11,10,3);
   const folders=['旅行','旅行/春天','旅行/冬天','壁纸','猫咪','随手拍'];
   window.state={seq:0,imm:false,db:{folders,items:folders.map((name,i)=>({name:'照片'+i+'.jpg',id:i+1,type:'图片',time:now-i*3600000,albums:[name],liked:false,trash:false,tags:['风景','插画'],size:8000}))},
    files:Array.from({length:48},(_,i)=>['p'+i,'图'+i+'.jpg',i%2?'cam':'shot',i%2?'相机':'截图',(now-86400000*Math.floor(i/6))/1000,0,now-86400000*Math.floor(i/6)])};
   window.Phone={
    snapshot:()=>JSON.stringify(state.db),mediaAccess:()=>2,pickerColumns:()=>5,pickerLayout:()=>{},
    mediaStart:()=>{const n=++state.seq;pickerLoading(n);pickerReady(n,state.files.length,2,false)},
    mediaLeave:()=>{},mediaPage:(n,i)=>JSON.stringify(state.files.slice(i,i+400)),
    detectImported:n=>{knownFiles(n,['p1'],1,2,0);knownFiles(n,['p12'],2,2,0)},
    mediaImport:(n,keys,dest,tags)=>{state.payload={keys:JSON.parse(keys),dest,tags};pickerAccepted();setTimeout(()=>complete('导入完成'),10)},
    immersive:on=>state.imm=on,
    update:(op,name,raw)=>{
     if(op!=='add')throw new Error('Unexpected operation '+op);
     for(const id of JSON.parse(raw))state.db.items.find(it=>it.id===id).albums.push(name);
     setTimeout(()=>complete('已加入收藏夹'),30);
    },
    arrange:(base,order,pins)=>{
     if(state.failOrder){state.failOrder=false;return setTimeout(()=>complete('模拟写入失败',true),20)}
     state.layout={base,order:JSON.parse(order),pins:JSON.parse(pins)};
     state.db.folders=state.db.folders.filter(f=>!state.layout.order.includes(f)).concat(state.layout.order.slice().reverse());
     state.db.pinned=state.layout.pins;setTimeout(()=>complete('已保存'),20);
    }
   };
  });
  await page.route('https://shiguang.invalid/**',r=>r.request().url().endsWith('.invalid/')?r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):r.fulfill({path:path.join(temp,'boat.jpg'),contentType:'image/jpeg'}));
  await page.goto('https://shiguang.invalid/');
  const btn=a=>page.locator('[data-go="'+a+'"]').last(),click=a=>btn(a).click(),selected=()=>page.evaluate(()=>[...picker.selected.keys()]);
  const aboveTiles=async selector=>assert(await page.evaluate(sel=>{
   const stack=element=>Number(getComputedStyle(element).zIndex);
   return stack(document.querySelector(sel))>stack(document.querySelector('.pickTile .check'));
  },selector),selector+' must cover the selection circles');
  await click('import');await click('choosemedia');await page.waitForSelector('.knownMark');
  assert.equal(await page.locator('.knownMark').count(),2);
  await click('hideKnown');assert.equal(await page.locator('[data-go="pick:p1"]').count(),0);
  const regressions=[];
  await page.evaluate(()=>{pickerPaused();Phone.mediaStart()});await page.waitForSelector('.pickTile');
  if(!await page.evaluate(()=>picker.hide&&picker.matches.length===46)){
   regressions.push('hide imported reset after app switch');await click('hideKnown');
  }
  await page.evaluate(()=>{
   const check=Phone.detectImported;
   Phone.detectImported=n=>{knownFiles(n,['p2'],1,2,0);window.finishCheck=()=>knownFiles(n,['p12'],2,2,0)};
   pickerPaused();Phone.mediaStart();Phone.detectImported=check;
  });
  assert.equal(await btn('pick:p1').count(),0);
  await click('pickDays');
  await page.evaluate(()=>finishCheck());
  assert.equal(await btn('pick:p1').count(),1);
  assert.equal(await btn('pick:p2').count(),0);
  if(await btn('pickDay:0').isVisible())await click('pickDay:0');
  else{await click('pickDays');await click('pickDay:0')}
  const firstDay=await selected();
  await click('pickDay:0');await click('pickerPanelClose');
  assert.deepEqual(firstDay,['p0','p1','p3','p4','p5'],'day selector used the old hidden list');
  await page.evaluate(()=>{pickerPaused();Phone.mediaStart()});
  await click('months');await click('month:202612');assert.equal(await page.evaluate(()=>picker.matches.length),46);
  const box=await btn('pick:p2').boundingBox(),cdp=await page.context().newCDPSession(page);
  const touch=(type,x,y)=>cdp.send('Input.dispatchTouchEvent',{type,touchPoints:type==='touchEnd'?[]:[{id:1,x,y}]});
  await touch('touchStart',box.x+20,box.y+20);await page.waitForSelector('#peekPhoto');
  await aboveTiles('#peekPhoto');
  await page.waitForSelector('.peekStage img:first-child[hidden]',{state:'attached'});
  assert.match(await page.locator('.peekLarge').getAttribute('src'),/p2[?]large=1/);
  await touch('touchEnd');await page.waitForTimeout(300);assert.equal(await page.locator('#peekPhoto').count(),0);
  assert.deepEqual(await selected(),[]);
  await click('pickDays');await aboveTiles('.pickShade');await click('pickDay:0');assert.deepEqual(await selected(),['p0','p2','p3','p4','p5']);
  await click('pickDay:0');assert.deepEqual(await selected(),[]);await click('pickDay:1');
  await page.locator('.dayDone').click();
  await click('pickRange');await click('pick:p4');await click('pick:p2');
  assert.deepEqual(await selected(),['p6','p7','p8','p9','p10','p11','p2','p3','p4']);
  await click('pickRange');await click('pick:p0');await page.evaluate(()=>goBack());
  assert.equal(await page.evaluate(()=>picker.range),null);assert.equal((await selected()).length,9);
  await click('pickReview');await click('pick:p9');await click('pickReview');
  await click('classify');await aboveTiles('.pickShade');await page.selectOption('#pickTarget',':new');
  await page.fill('#newPickFolder','旅行/海边');await page.fill('#pickTags','海边，假期 海边');await click('pickTag:0');
  const firstTag=await page.evaluate(()=>tagList[0].name);
  await page.locator('#pickClassForm button[type=submit]').click();
  assert.match(await page.locator('#importDest').textContent(),/旅行\/海边/);
  await click('pickSubmit');await page.waitForSelector('#layer:empty',{state:'attached'});
  assert.deepEqual(await page.evaluate(()=>state.payload),{keys:['p6','p7','p8','p10','p11','p2','p3','p4'],dest:'旅行/海边',tags:'海边 假期 '+firstTag});
  console.log('Imported badges, hide, touch hold and release, filtered days, reverse range, cancellation, review and import target passed');
  await click('open:1');await page.locator('.view > img').tap();await page.waitForSelector('.viewer.immersive');
  assert(await page.evaluate(()=>state.imm));await page.keyboard.press('ArrowRight');
  assert.equal(await page.evaluate(()=>viewId),2);assert(await page.locator('.viewer.immersive').count());
  await page.evaluate(()=>goBack());assert(!await page.evaluate(()=>state.imm));
  await page.locator('.view > img').tap();await page.locator('.view > img').tap();await page.waitForTimeout(420);
  assert(!await page.evaluate(()=>state.imm));assert.match(await page.locator('.view > img').evaluate(e=>e.style.transform),/2.5/);
  const problems=[];
  await touch('touchStart',130,350);await touch('touchMove',275,350);
  await touch('touchMove',131,350);await touch('touchEnd');await page.waitForTimeout(390);
  if(await page.evaluate(()=>state.imm)){problems.push('return drag became tap');await page.evaluate(()=>goBack())}
  await touch('touchStart',105,350);await touch('touchMove',362,350);await touch('touchEnd');
  assert(await page.evaluate(()=>zoom.x>180));
  const pan=()=>page.evaluate(()=>[viewId,zoom.img.isConnected,zoom.scale,zoom.x,zoom.y]);
  const beforeFiling=await pan();
  await btn('assign').tap();await btn('put:0').waitFor();await page.evaluate(()=>goBack());
  assert.deepEqual(await pan(),beforeFiling);
  await btn('assign').tap();await btn('put:0').tap();await page.waitForFunction(()=>!busy&&!document.querySelector('.sheet'));
  assert.deepEqual(await pan(),beforeFiling);
  assert(await page.evaluate(()=>find(2).albums.includes('随手拍')&&!document.querySelector('.viewer').inert));
  assert.equal(await page.locator('#notice').innerText(),'已加入收藏夹');
  await page.setViewportSize({width:806,height:350});await page.waitForTimeout(170);
  const valid=await page.evaluate(()=>{
   const z=zoom,img=z.img,fit=Math.min(img.clientWidth/img.naturalWidth,img.clientHeight/img.naturalHeight);
   return z.scale===2.5&&Math.abs(z.x)<=Math.max(0,(fit*img.naturalWidth*z.scale-img.clientWidth)/2)+1;
  });
  if(!valid)problems.push('offscreen zoom after rotation');
  assert.deepEqual(problems,[]);
  await page.setViewportSize({width:390,height:806});await page.waitForTimeout(150);
  console.log('Pan returning to origin and rotated zoom boundaries passed');
  await page.locator('.view > img').tap();await page.locator('.view > img').tap();
  await page.waitForFunction(()=>zoom.scale===1);
  await touch('touchStart',310,350);await touch('touchMove',80,350);await touch('touchEnd');
  assert.equal(await page.evaluate(()=>viewId),3);
  await touch('touchStart',80,350);await touch('touchMove',310,350);await touch('touchEnd');
  assert.equal(await page.evaluate(()=>viewId),2);
  console.log('Touch filing and cancelling maintained the panned image. Both swipe directions passed');
  await click('close');await click('albums');await click('sortFolders');
  await click('placeFolder:5');await click('pin:5');
  const labels=()=>page.locator('.sortFolder .grow').allTextContents();
  assert.deepEqual(await labels(),['旅行','随手拍','猫咪','壁纸']);
  const grip=await btn('drag:2').boundingBox(),x=grip.x+15,y=grip.y+15;
  const target=await btn('placeFolder:0').boundingBox(),tx=target.x+target.width/2,ty=target.y+target.height/2;
  await touch('touchStart',x,y);
  for(let i=1;i<=9;i++)await touch('touchMove',x+(tx-x)*i/9,y+(ty-y)*i/9);
  await touch('touchEnd');await page.waitForTimeout(150);
  assert.deepEqual(await labels(),['旅行','壁纸','随手拍','猫咪']);await page.evaluate(()=>state.failOrder=true);await click('saveOrder');
  await page.waitForFunction(()=>!busy);
  if((await labels()).join('/')!=='旅行/壁纸/随手拍/猫咪')regressions.push('folder order lost on failure');
  assert.deepEqual(regressions,[]);await click('saveOrder');
  await page.waitForSelector('.pinFlag');assert.deepEqual(await page.evaluate(()=>state.layout),{base:'',order:['旅行','壁纸','随手拍','猫咪'],pins:['旅行']});
  await page.locator('.albums .album').first().click();await click('sortFolders');assert.equal((await labels()).length,2);
  await click('close');await page.setViewportSize({width:320,height:600});await click('import');await click('choosemedia');
  await page.waitForSelector('.knownMark');assert(await page.locator('.picker').evaluate(el=>el.scrollWidth===el.clientWidth));
  await page.screenshot({path:path.join(temp,'pick16-small.png')});assert.deepEqual(errors,[]);
  console.log('Tap immersive, next, back, double-tap zoom, pin, touch drag, reorder, child folders and small screens passed');
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
