// Mobile collection grid. Real application page, simulated Android bridge and sample content.
const {chromium}=require('playwright');
const assert=require('node:assert/strict'),path=require('node:path');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const page=await browser.newPage({viewport:{width:360,height:720},hasTouch:true,isMobile:true});
 const errors=[];
 page.on('pageerror',e=>errors.push(e.message));
 page.setDefaultTimeout(4800);
 try{
  await page.addInitScript(()=>{
   const names=['置顶','旅行','猫咪','天空','海边','日记','海边照片与视频的长名字','<img src=x>'];
   for(let i=9;i<=90;i++)names.push('收藏夹 '+i);
   const children=['旅行/常看','旅行/海边','旅行/海边/灯塔','旅行/春天','旅行/夏天','旅行/秋天','旅行/冬天','旅行/夜色','旅行/傍晚','旅行/草原','旅行/雨林'];
   window.model={folders:names.concat(children).reverse(),items:[{id:1,type:'图片',size:3456,time:Date.now(),albums:['旅行','旅行/海边/灯塔'],name:'海边.jpg',tags:[],liked:false,trash:false}],
    pinned:['置顶','旅行/常看'],covers:[['旅行',1]]};
   window.revision='start';window.writes=[];window.configTest={columns:3,dark:false,privateView:false};
   window.Phone={
    options:()=>JSON.stringify(configTest),snapshot:()=>JSON.stringify(model),snapshotRevision:()=>revision,
    folderLayout:n=>configTest.folderColumns=n,memberships:()=>{},
    arrange:(base,paths,pins,rev)=>{
     if(rev!==revision)throw Error('stale request');
     const order=JSON.parse(paths),fixed=JSON.parse(pins);
     if(window.failOnce){failOnce=false;setTimeout(()=>complete('测试写入失败',true),10);return}
     writes.push({base,order,fixed,rev});
     model.folders=model.folders.filter(f=>!order.includes(f)).concat(order.slice().reverse());
     model.pinned=model.pinned.filter(f=>!order.includes(f)).concat(fixed);
     window.revision+='x';setTimeout(()=>complete('顺序已保存'),15);
    }
   };
  });
  const home='https://shiguang.invalid/';
  await page.route(home+'**',r=>r.request().url()===home?r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):
   r.fulfill({path:path.join(__dirname,'boat.jpg'),contentType:'image/jpeg'}));
  await page.goto(home);
  const run=(fn,arg)=>page.evaluate(fn,arg),btn=a=>page.locator('[data-go="'+a+'"]').last(),tap=a=>btn(a).tap();
  const ready=()=>page.waitForFunction(()=>!busy),rows=()=>page.locator('.sortFolder b').allTextContents();
  const touch=await page.context().newCDPSession(page);
  const send=(type,...pts)=>touch.send('Input.dispatchTouchEvent',{type,touchPoints:pts.map(([x,y],id)=>({id,x,y}))});
  async function point(a,fx=.5,fy=.5){const b=await btn(a).boundingBox();return [b.x+b.width*fx,b.y+b.height*fy]}
  async function move(first,last,end='touchEnd',ticks=8){
   await send('touchStart',first);
   for(let i=1;i<=ticks;i++)await send('touchMove',first.map((n,k)=>n+(last[k]-n)*i/ticks));
   if(end)await send(end);
   await page.waitForTimeout(70);
  }
  const columns=()=>run(()=>getComputedStyle(main.querySelector('.folderGrid')).gridTemplateColumns.split(' ').length);
  const visible=()=>run(()=>Array.from(main.querySelectorAll('.album')).filter(n=>{
   const r=n.getBoundingClientRect(),a=main.getBoundingClientRect();return r.top>=a.top&&r.bottom<=a.bottom+.5;
  }).length);
  const density=async n=>{await tap('folderDensity');await tap('folderCols:'+n);assert.equal(await columns(),n)};
  const scroll=async (id,n)=>{await run(([id,n])=>document.querySelector(id).scrollTop=n,[id,n]);await page.waitForTimeout(150)};
  await tap('albums');assert.equal(await columns(),3);assert.equal(await visible(),15);
  assert.equal(await page.locator('.albums .album img').count(),1);
  await density(4);assert.equal(await visible(),24);
  assert.deepEqual(await run(()=>[configTest.folderColumns,columns,configTest.columns]),[4,3,3]);
  await density(5);assert((await visible())>=30);
  for(const [width,height] of [[320,600],[360,720],[393,852],[720,360]]){
   await page.setViewportSize({width,height});
   for(const n of [2,3,4,5]){
    await density(n);
    assert(await run(()=>main.scrollWidth<=main.clientWidth&&document.documentElement.scrollWidth<=innerWidth&&
      Array.from(main.querySelectorAll('.album')).every(el=>el.offsetWidth>=48&&el.offsetHeight>=48)&&
      document.querySelector('header .line').scrollWidth<=document.querySelector('header .line').clientWidth));
   }
  }
  await page.setViewportSize({width:360,height:720});await density(3);
  await send('touchStart',[52,200],[308,200]);await send('touchMove',[90,200],[270,200]);await send('touchEnd');
  assert.equal(await columns(),4);assert.equal(await run(()=>columns),3);
  await scroll('#main',940);
  const first=await run(()=>firstVisibleFolder(main.querySelector('.albums'),main).dataset.go);
  await density(3);
  assert(await btn(first).evaluate(c=>{const r=c.getBoundingClientRect();return r.bottom>document.querySelector('header').getBoundingClientRect().bottom&&r.top<innerHeight/2}));
  await page.waitForTimeout(165);await tap(first);await tap('back');
  assert(await btn(first).evaluate(n=>n.getBoundingClientRect().bottom<=document.querySelector('nav').getBoundingClientRect().top+1));
  await scroll('#main',0);
  console.log('Mobile: 15 and 24 complete cards at 360x720, 2-5 columns, small screens, pinch and position passed');
  const initial=await run(()=>childFolders('').map(a=>leaf(a.name)));
  assert.deepEqual(initial.slice(0,3),['置顶','旅行','猫咪']);
  // A scroll or a cancelled drag must not open a folder or change order.
  await move(await point('album:4'),[130,88]);
  await page.waitForFunction(()=>main.scrollTop>0&&performance.now()-(scrollTimes.get(main)||0)>180);
  assert(await run(()=>album===-1&&!folderDraft));
  await scroll('#main',0);
  await send('touchStart',await point('album:4'));await page.waitForTimeout(610);await send('touchEnd');await page.waitForTimeout(140);
  assert.equal(await run(()=>folderDraft.selected),4);
  assert.equal(await btn('placeFolder:4').getAttribute('aria-pressed'),'true');
  await tap('placeFolder:1');
  assert.deepEqual((await rows()).slice(0,5),['置顶','海边','旅行','猫咪','天空']);
  await tap('folderUndo');assert.deepEqual(await rows(),initial);
  await tap('placeFolder:3');await tap('folderFirst');
  assert.deepEqual((await rows()).slice(0,3),['置顶','天空','旅行']);
  await tap('folderUndo');
  await tap('placeFolder:4');await tap('folderLast');
  assert.equal((await rows()).at(-1),'海边');
  assert(await run(()=>$('#folderScroll').scrollTop>500));
  await tap('folderUndo');
  await scroll('#folderScroll',0);
  await tap('placeFolder:4');await tap('placeFolder:0');
  assert.deepEqual(await rows(),initial);assert.match(await page.locator('#folderHint').textContent(),/置顶/);
  await tap('pin:4');assert.equal((await rows())[0],'海边');
  await tap('placeFolder:4');await tap('pin:4');assert.deepEqual((await rows()).slice(0,2),['置顶','海边']);
  await tap('folderUndo');await tap('folderUndo');assert.deepEqual(await rows(),initial);
  assert(await btn('saveOrder').isDisabled());
  await move(await point('drag:5'),await point('placeFolder:2'),'touchCancel');
  assert.deepEqual(await rows(),initial);
  assert.equal(await page.locator('#folderGhost').count(),0);
  await move(await point('drag:5'),await point('placeFolder:1'));
  assert.deepEqual((await rows()).slice(0,4),['置顶','日记','旅行','猫咪']);
  await tap('folderUndo');
  await move(await point('drag:4'),[270,654],null);
  await page.waitForTimeout(440);assert(await run(()=>$('#folderScroll').scrollTop>15));
  await send('touchEnd');await page.waitForTimeout(100);
  assert((await rows()).indexOf('海边')>=12);
  await tap('close');assert.deepEqual(await run(()=>writes),[]);
  await tap('sortFolders');assert.deepEqual(await rows(),initial);
  await tap('drag:3');assert.equal(await run(()=>folderDraft.selected),3);
  await tap('placeFolder:1');
  await run(()=>window.failOnce=true);await tap('saveOrder');await ready();
  assert.equal((await rows())[1],'天空');
  await tap('saveOrder');await ready();
  assert.deepEqual(await run(()=>writes[0].order.slice(0,4)),['置顶','天空','旅行','猫咪']);
  assert.deepEqual(await run(()=>writes[0].fixed),['置顶']);
  assert.deepEqual(await page.locator('main .album b').allTextContents().then(a=>a.slice(0,4)),['置顶','天空','旅行','猫咪']);
  console.log('Long press, tap, pinned groups, first/last, scroll, drop, cancel, undo, write retry passed');
  await page.waitForTimeout(150);
  await page.locator('.albums .album').nth(2).tap();
  assert.equal(await page.locator('.branch .album').count(),6);
  await tap('toggleBranch');assert.equal(await page.locator('.branch .album').count(),10);
  await tap('sortFolders');
  const sub=await run(()=>folderDraft.order.slice());
  await tap('placeFolder:'+sub[2]);await tap('placeFolder:'+sub[1]);await tap('saveOrder');await ready();
  assert.equal(await run(()=>writes[1].base),'旅行');
  assert.equal(await run(()=>writes[1].order[1]),'旅行/春天');
  assert.equal(await run(()=>folderPath()),'旅行');
  await tap('back');
  await page.setViewportSize({width:320,height:600});
  await run(()=>{dark=true;applyTheme()});
  await density(5);await tap('sortFolders');
  await page.locator('.folderTarget').nth(4).tap();
  await page.setViewportSize({width:645,height:330});
  assert(await run(()=>folderDraft.selected>=0&&$('#folderActions').getBoundingClientRect().bottom<=innerHeight&&
    $('#folderActions').scrollWidth<=$('#folderActions').clientWidth&&$('#folderScroll').clientWidth===$('#folderScroll').scrollWidth));
  await tap('folderLast');
  assert(await run(()=>{const bottom=$('.folderRows').lastElementChild.getBoundingClientRect(),r=$('#folderScroll').getBoundingClientRect();
   return bottom.bottom<=r.bottom+1&&bottom.top>=r.top-1&&$('.folderRows').getBoundingClientRect().bottom>=bottom.bottom;
  }));
  await run(()=>{libraryRevision='different'});await tap('saveOrder');
  assert.equal(await run(()=>writes.length),2);assert.match(await page.locator('#notice').textContent(),/变化/);
  await page.keyboard.press('Escape');assert.equal(await run(()=>folderDraft),null);
  await page.setViewportSize({width:360,height:720});await tap('home');await tap('open:1');await tap('assign');
  assert.deepEqual(await page.locator('#memberList .memberRow .grow').evaluateAll(all=>all.slice(0,5).map(n=>n.firstChild.textContent)),['置顶','天空','旅行','旅行/常看','旅行/春天']);
  assert.equal(await page.locator('#memberList img[src=x],#main img[src=x]').count(),0);
  await run(()=>{model.folders.push('缺少父目录/保留这一项');reload()});
  assert(await run(()=>folderChoices().length===albums.length&&folderChoices().some(a=>a.name==='缺少父目录/保留这一项')));
  assert.deepEqual(errors,[]);
  console.log('Child and parent order, rotation, stale edit, filing order and text escaping passed');
 }finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1});
