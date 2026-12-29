const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const b=await chromium.launch({executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe',headless:true});
 try{
  const page=await b.newPage({isMobile:true,viewport:{width:390,height:805},hasTouch:true});
  page.setDefaultTimeout(4200);
  const errors=[];page.on('pageerror',e=>{errors.push(e.message);console.error(e.message)});
  const temp=path.resolve(process.argv[2]||'scratch');
  await page.addInitScript(()=>{
   const dates=Math.floor(Date.now()/1000);
   window.model={version:0,access:0,cols:5,asked:false,chosen:null,destination:'',systemCalls:0,allow:true,files:Array.from({length:20013},(_,i)=>[(i%11===10?'v':'p')+i,'手机'+i+(i%11===10?'.mp4':'.jpg'),i%2?'a':'b',i%2?'相机':'截图',dates-i*3600,i%11===10?68:0])};
   window.Phone={
    snapshot:()=>JSON.stringify({folders:['旅行'],items:Array.from({length:95},(_,i)=>({id:i+1,name:'图片'+i+'.jpg',time:Date.now()-i,trash:false,liked:false,size:30,albums:['旅行'],type:'图片'}))}),
    mediaAccess:()=>model.access,pickerColumns:()=>model.cols,pickerLayout:n=>model.cols=n,
    mediaLeave:()=>{model.version++;},
    mediaStart:(dest,ask)=>{
     if(ask){model.asked=true;if(model.allow)model.access=1}
     model.destination=dest;
     if(!model.access){pickerDenied();return}
     const seq=++model.version;pickerLoading(seq);setTimeout(()=>pickerReady(seq,model.files.length,model.access,false),5)
    },
    mediaPage:(seq,offset)=>JSON.stringify(seq===model.version?model.files.slice(offset,offset+400):[]),
    mediaImport:(seq,keys)=>{model.chosen=JSON.parse(keys);pickerAccepted();setTimeout(()=>complete('已导入'),50)},
    choose:()=>model.systemCalls++,leave:()=>{},layout:()=>{}
   };
  });
  await page.route('https://shiguang.invalid/**',r=>r.request().url().endsWith('.invalid/')?r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):r.fulfill({path:path.join(temp,'boat.jpg'),contentType:'image/jpeg'}));
  await page.goto('https://shiguang.invalid/');
  const click=a=>page.locator('[data-go="'+a+'"]').last().click();
  const count=()=>page.evaluate(()=>picker.selected.size);
  const open=async()=>{await click('import');await click('choosemedia')};
  await open();assert.equal(await page.evaluate(()=>model.asked),false);
  await click('systemMedia');assert.equal(await page.evaluate(()=>model.systemCalls),1);
  await open();await page.evaluate(()=>model.allow=false);await click('allowPicker');await page.waitForSelector('[data-go="deviceSettings"]');
  await page.evaluate(()=>model.allow=true);await click('allowPicker');await page.waitForSelector('.pickTile');
  assert.equal(await page.locator('.pickRow').first().locator('button').count(),5);
  assert(await page.locator('.pickTile').count()<110);
  assert.equal(await page.locator('#pickCount').innerText(),'20013 项');
  await page.waitForFunction(()=>Array.from(document.querySelectorAll('.pickTile img')).every(im=>im.complete&&im.naturalWidth>0));
  await page.screenshot({path:path.join(temp,'picker.png')});
  const numbering=await page.evaluate(()=>{
   const box=document.querySelector('#pickScroll');
   startRange();rangeTap('p0');rangeTap('p20012');
   const ordinals=picker.numbers;
   for(let i=1;i<=10;i++){box.scrollTop=box.scrollHeight*i/10;drawRows()}
   const last=()=>document.querySelector('[data-go="pick:p20012"] .check').textContent;
   const result=[last(),ordinals===picker.numbers];
   pickOne('p0');result.push(last());
   startRange();rangeTap('p0');rangeTap('p0');result.push(last());
   picker.selected.clear();refreshPickMarks();box.scrollTop=0;drawRows();
   return result;
  });
  assert.deepEqual(numbering,['20013',true,'20012','20012']);
  console.log('20,013 selections reuse ordinal numbers on scroll and renumber after edits');
  const simulateMistap=async(selector,mode)=>page.evaluate(([selector,mode])=>{
   const t=document.querySelector(selector);
   const fire=(name,y)=>t.dispatchEvent(new PointerEvent(name,{pointerId:31,isPrimary:true,pointerType:'touch',clientX:25,clientY:y,button:0,bubbles:true}));
   fire('pointerdown',250);
   if(mode==='backtrack'){fire('pointermove',258);fire('pointermove',250)}
   if(mode==='cancel')fire('pointercancel',251);
   if(mode==='scroll')t.closest('#pickScroll,#main').scrollTop+=3;
   fire('pointerup',mode==='release'?283:250);
   t.dispatchEvent(new MouseEvent('click',{detail:1,bubbles:true,cancelable:true}));
  },[selector,mode]);
  for(const mode of ['backtrack','release','cancel','scroll']){
   await simulateMistap('.pickTile',mode);
   assert.equal(await count(),0,'scroll click leaked '+mode);
  }
  // Actual Chromium touch sequence followed by a tap that brakes the fling.
  const cdp=await page.context().newCDPSession(page);
  const touch=(type,y)=>cdp.send('Input.dispatchTouchEvent',{type,touchPoints:type==='touchEnd'?[]:[{id:9,x:112,y}]});
  async function swipe(){
   await touch('touchStart',613);
   for(let i=1;i<=8;i++){await touch('touchMove',613-i*40);await page.waitForTimeout(10)}
   await touch('touchEnd',0);
   await page.waitForTimeout(40);await page.touchscreen.tap(112,350);await page.waitForTimeout(240);
  }
  await swipe();assert.equal(await count(),0,'momentum tap leaked');
  assert(await page.evaluate(()=>document.querySelector('#pickScroll').scrollTop)>200);
  await page.touchscreen.tap(112,347);assert.equal(await count(),1,'intentional tap blocked');
  await page.touchscreen.tap(112,347);assert.equal(await count(),0);
  await page.evaluate(()=>document.querySelector('#pickScroll').scrollTop=1e7);
  await page.waitForSelector('[data-go="pick:p20012"]');await click('pick:p20012');assert.equal(await count(),1);
  const reveal=page.locator('[data-go="showFilters"]');
  assert(await reveal.isVisible(),'downward browsing must expose a compact way to bring search back');
  const tall=await page.locator('#pickScroll').evaluate(e=>e.clientHeight);
  await click('showFilters');
  assert(await page.locator('#pickSearch').isVisible(),'expand picker tools');
  assert(tall>await page.locator('#pickScroll').evaluate(e=>e.clientHeight)+50,'compact mode must give the gallery more room');
  await click('pickDensity');await click('pickCols:6');
  assert.equal(await page.evaluate(()=>model.cols),6);
  await page.selectOption('#deviceAlbum','a');await click('pickType:视频');
  await page.fill('#pickSearch','手机21.mp4');assert.equal(await page.locator('.pickTile').count(),1);
  await click('pick:v21');assert.equal(await count(),2);
  await click('pickReview');assert.equal(await page.locator('.pickTile').count(),2);
  assert.equal(await page.evaluate(()=>picker.cols),3);await click('pickDensity');await click('pickCols:4');
  await click('pick:p20012');assert.equal(await count(),1);
  await click('pickReview');assert.deepEqual(await page.evaluate(()=>[model.cols,picker.cols]),[6,6]);
  await page.evaluate(()=>{pickerPaused();Phone.mediaStart('',false)});await page.waitForSelector('.pickTile');
  assert.equal(await count(),1);
  await page.evaluate(()=>{model.files=model.files.filter(i=>i[0]!=='v21');pickerPaused();Phone.mediaStart('',false)});
  await page.waitForSelector('[data-go="usePartial"]');
  assert.equal(await page.locator('.pickTile').count(),0);
  await click('usePartial');
  await page.waitForSelector('[data-go="pickReset"]');assert.equal(await count(),0);
  await click('pickReset');await click('close');
  console.log('Picker grant, denial, system alternative, long scroll, 20,013 entries, filters, selection review and revoked item passed');
  for(const mode of ['backtrack','release','cancel','scroll'])await simulateMistap('.grid .thumb',mode);
  assert(!await page.evaluate(()=>choosing||viewId!==null));
  await swipe();assert(!await page.evaluate(()=>choosing||viewId!==null));
  await page.touchscreen.tap(112,349);await page.waitForSelector('.viewer');await click('close');
  const first=page.locator('.grid .thumb').nth(14);await first.scrollIntoViewIfNeeded();await page.waitForTimeout(150);
  const box=await first.boundingBox();
  await page.mouse.move(box.x+20,box.y+20);await page.mouse.down();await page.waitForTimeout(610);await page.mouse.up();
  assert.equal(await page.evaluate(()=>sel.size),1);await click('cancel');
  console.log('Real touch drag and fling brakes, synthetic residual clicks after movement and cancellation, separate tap and gallery long press passed');
  await click('albums');await click('album:0');await open();await page.waitForSelector('.pickTile');
  assert.equal(await page.locator('.pickRow').first().locator('button').count(),6);
  await page.setViewportSize({width:320,height:600});await click('pick:p1');await click('pick:p2');
  assert.equal(await page.evaluate(()=>model.chosen),null);
  assert(await page.locator('.picker').evaluate(el=>el.scrollWidth===el.clientWidth));
  await click('pickSubmit');await page.waitForSelector('#layer:empty',{state:'attached'});
  assert.deepEqual(await page.evaluate(()=>[model.destination,model.chosen]),['旅行',['p1','p2']]);
  assert.deepEqual(errors,[]);
  console.log('Saved column count, narrow screen, multi-select and explicit import to selected album passed');
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
