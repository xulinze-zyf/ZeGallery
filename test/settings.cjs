const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const b=await chromium.launch({executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe',headless:true});
 try{
  const page=await b.newPage({viewport:{width:360,height:740},hasTouch:true});
  const temp=path.resolve(process.argv[2]||'scratch'),errors=[];
  page.on('pageerror',e=>errors.push(e.message));
  page.setDefaultTimeout(3500);
  await page.addInitScript(()=>{
   const cfg={columns:3,dark:false,locked:false,privateView:false};
   const files=Array.from({length:15},(_,i)=>({id:i+1,name:'测试'+(i+1)+'.jpg',time:Date.now()-i*3000,albums:[],size:(i+1)*2850000,type:'图片',liked:false,trash:false,hidden:false}));
   window.testData={cfg,files};
   window.Phone={
    options:()=>JSON.stringify(cfg),snapshot:()=>JSON.stringify({folders:[],items:files.filter(it=>it.hidden===cfg.privateView)}),
    setLock:on=>{cfg.locked=on;setTimeout(()=>lockChanged(true),10)},
    layout:(cols,dark)=>{cfg.columns=cols;cfg.dark=dark},
    space:clear=>setTimeout(()=>spaceResult(clear?0:300000,0,1550000000,clear?300000:-1),20),
    compare:()=>setTimeout(()=>{scanProgress(13,15);scanFinished([[1,2],[3,4,5]],15,0)},20),
    update:(op,folder,ids)=>{for(const it of files)if(JSON.parse(ids).includes(it.id))it.trash=op==='trash';setTimeout(()=>complete('更新'),25)},
    privacy:ids=>{for(const it of files)if(JSON.parse(ids).includes(it.id))it.hidden=!cfg.privateView;setTimeout(()=>complete('保存'),10)},
    privateGallery:()=>{cfg.privateView=true;privateView=true;privateClosed()},
    leave:()=>{cfg.privateView=false;privateView=false;privateClosed()}
   };
  });
  await page.route('https://shiguang.invalid/**',route=>route.request().url().endsWith('.invalid/')?route.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):route.fulfill({path:path.join(temp,'boat.jpg'),contentType:'image/jpeg'}));
  await page.goto('https://shiguang.invalid/');
  const click=k=>page.locator('[data-go="'+k+'"]').last().click();
  await click('settings');await click('lock');await page.waitForSelector('[data-go="lockNow"]');
  await click('dark');await click('columns:4');
  assert.deepEqual(await page.evaluate(()=>[testData.cfg.columns,testData.cfg.dark,document.documentElement.className]),[4,true,'dim']);
  await click('close');
  assert.equal(await page.locator('.grid').first().evaluate(el=>getComputedStyle(el).gridTemplateColumns.split(' ').length),4);
  await page.evaluate(()=>{
   const grid=document.querySelector('main .grid');
   for(const [kind,d] of [['touchstart',80],['touchmove',112],['touchend',0]]){
    const event=new Event(kind,{bubbles:true,cancelable:true});
    event.touches=[{clientX:70,clientY:180},{clientX:70+d,clientY:180}];
    grid.dispatchEvent(event);
   }
  });
  assert.equal(await page.evaluate(()=>testData.cfg.columns),3);
  await page.waitForTimeout(350);
  await click('settings');await click('dark');await click('space');await click('large');
  assert.equal(await page.locator('.reviewGrid .thumb').first().getAttribute('data-go'),'open:15');
  await click('backSpace');await click('clearCache');await click('clearYes');
  await page.waitForSelector('.stats');assert.equal(await page.locator('[data-go="clearCache"]').count(),0);
  await click('similar');await click('compare');await page.waitForSelector('.reviewGrid');
  await page.screenshot({path:path.join(temp,'similar.png')});
  await click('open:1');await click('next');await click('close');
  await click('mark:1');await click('mark:2');
  assert.equal(await page.locator('.choice.chosen').count(),1);
  await click('reviewTrash');await click('reviewYes');await page.waitForSelector('[data-go="settings"]');
  assert.deepEqual(await page.evaluate(()=>testData.files.filter(x=>x.trash).map(x=>x.id)),[1]);
  console.log('Layout settings, pinch, theme, cache, large file order, comparison, last-copy guard and review passed');
  await click('select');await click('open:2');await click('more');await click('privacy');await click('privacyYes');
  await page.waitForSelector('[data-go="settings"]');
  assert.equal(await page.locator('[data-go="open:2"]').count(),0);
  await click('settings');await click('private');await page.waitForSelector('.privateNav');
  assert.equal(await page.locator('.grid .thumb').count(),1);
  assert.equal(await page.locator('[data-go="import"]').count(),0);
  await click('select');await click('open:2');await click('more');await click('recycle');await click('confirmTrash');
  await page.waitForSelector('text=暂时没有隐私收藏');
  await click('trash');await click('open:2');await click('recover');
  await page.waitForSelector('text=回收站为空');
  await click('home');await click('select');await click('open:2');await click('privacy');await click('privacyYes');
  await page.waitForSelector('text=暂时没有隐私收藏');await click('leavePrivate');
  await page.waitForSelector('[data-go="open:2"]');
  await page.setViewportSize({width:320,height:600});await click('settings');await click('space');
  await page.waitForSelector('.stats');
  assert(await page.locator('.sheet').evaluate(e=>e.scrollWidth===e.clientWidth));
  assert.deepEqual(errors,[]);
  console.log('Private mode move, private recycle bin, restore, return to normal gallery and narrow screen passed.');
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
