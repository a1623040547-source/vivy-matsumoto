// Run with node tests/fieldkit.mjs. CHROME and PLAYWRIGHT_CORE may point to local installs.
// An isolated, disposable Chromium profile opens the user-facing file directly.
import { createRequire } from 'node:module'
import { fileURLToPath } from 'node:url'
import { readFile, writeFile } from 'node:fs/promises'
import { createHash } from 'node:crypto'
import assert from 'node:assert/strict'

const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_CORE || 'playwright-core')
const entry = new URL('../examples/fieldkit/index.html', import.meta.url)
const evidence = ext => fileURLToPath(new URL('../evidence/fieldkit'+ext, import.meta.url))
const hash = bytes => createHash('sha256').update(bytes).digest('hex')
const browser = await chromium.launch({
  executablePath:process.env.CHROME || undefined, headless:true,
  args:['--disable-background-networking','--disable-sync','--no-first-run']
})
const report = { browser:browser.version(),checks:[],external:[],errors:[] }
function check(label,details=true) {
  console.log(label,details)
  report.checks.push({label,details})
}
const viewport={width:1220,height:840}
const context=await browser.newContext({viewport,acceptDownloads:true,locale:'zh-CN',serviceWorkers:'block'})
await context.route('**/*',route=>{
  const target = new URL(route.request().url())
  if(target.protocol==='file:' && target.href.startsWith(new URL('.',entry).href))return route.continue()
  if(['data:','blob:'].includes(target.protocol))return route.continue()
  report.external.push(target.origin)
  return route.abort()
})
let page=await context.newPage()
page.setDefaultTimeout(4500)
page.on('pageerror',e=>report.errors.push(e.message))
page.on('websocket',s=>report.external.push(new URL(s.url()).origin))
const snap = async (suffix,fullPage=false)=>{
  await page.evaluate(()=>document.fonts.ready)
  await page.waitForTimeout(240)
  await page.screenshot({path:evidence('-'+suffix+'.png'),fullPage,animations:'disabled'})
}
async function resize(width,height=740) {
  await page.setViewportSize({width,height})
  await page.evaluate(()=>document.fonts.ready)
  const layout=await page.evaluate(()=>({
    viewport:innerWidth,width:document.documentElement.scrollWidth,
    clipped:[...document.querySelectorAll('button,label,h1,h2')].filter(n=>n.offsetWidth &&
      n.clientWidth>0 && n.scrollWidth>n.clientWidth+2).map(n=>n.innerText.slice(0,20))
  }))
  assert.ok(layout.width<=width+1,JSON.stringify(layout))
  return layout
}
const id=key=>page.locator('#'+key)
const click=key=>id(key).click()
const box=name=>page.getByRole('checkbox',{name,exact:true})
const remove=name=>page.getByRole('button',{name:'删除 '+name,exact:true}).click()
const order=mode=>page.locator('[data-sort="'+mode+'"]').click()
const rowNames=()=>page.locator('#list .row b').allTextContents()
const count=async expected=>assert.equal(await id('left').innerText(),String(expected))
const add=async (name,grams='')=>{
  await click('new')
  await id('item').fill(name)
  await id('grams').fill(grams)
  await id('category').selectOption({label:'其他'})
  await page.getByRole('button',{name:'添加',exact:true}).click()
  assert.ok(await id('entry').isHidden())
}
const exportAll=async()=>{
  const file=page.waitForEvent('download')
  await click('export')
  const download=await file
  assert.equal(download.suggestedFilename(),'周末短途清单.txt')
  const bytes=await readFile(await download.path())
  assert.equal(bytes.subarray(0,3).toString('hex'),'efbbbf')
  const text=new TextDecoder('utf-8',{fatal:true}).decode(bytes)
  return {text,digest:hash(bytes)}
}
try {
  report.html=hash(await readFile(entry))
  await context.setOffline(true)
  await page.goto(entry.href)
  const base=await rowNames()
  assert.ok(base.length>0)
  await count(base.length)
  assert.match(await id('storage').innerText(),/已保存/)
  await snap('desktop')
  const first='袖珍笔记本'
  const second='河畔图册 👩‍🎨'
  await add(first,'2')
  await count(base.length+1)
  await click('undo')
  assert.deepEqual(await rowNames(),base)
  await add(first,'2')
  await add(second)
  await box(first).check()
  await count(base.length+1)
  await click('undo')
  assert.ok(!await box(first).isChecked())
  await box(first).check()
  await remove(first)
  assert.equal(await box(first).count(),0)
  await click('undo')
  assert.ok(await box(first).isChecked())
  await count(base.length+1)
  check('add, delete, check and undo',base.length)
  await order('group')
  const groups=await page.locator('#list h2').allTextContents()
  assert.ok(groups.length>=2)
  assert.ok(groups.at(-1).startsWith('其他'))
  assert.deepEqual((await rowNames()).slice(-2),[first,second])
  await order('light')
  const weights=(await page.locator('#list small').allTextContents()).map(t=>Number(t.match(/(\d+) g$/)?.[1]||Infinity))
  assert.deepEqual(weights,[...weights].sort((a,b)=>a-b))
  assert.equal((await rowNames())[0],first)
  assert.equal((await rowNames()).at(-1),second)
  await order('todo')
  const ordered=await rowNames()
  assert.equal(ordered.at(-1),first)
  assert.deepEqual(ordered.slice(0,-1),[...base,second])
  check('group, light and todo',groups)
  await click('remaining')
  assert.deepEqual(await rowNames(),[...base,second])
  await page.reload()
  await count(base.length+1)
  assert.deepEqual(await rowNames(),[...base,second])
  assert.equal(await id('remaining').getAttribute('aria-pressed'),'true')
  assert.equal(await page.locator('[data-sort=todo]').getAttribute('aria-pressed'),'true')
  const {text,digest}=await exportAll()
  const lines=text.split(/\r?\n/).filter(line=>line.startsWith('['))
  assert.equal(lines.length,ordered.length)
  assert.ok(lines.every((line,index)=>line.startsWith((index===lines.length-1?'[x] ':'[ ] ')+ordered[index]+' · ')))
  assert.ok(lines.at(-1).endsWith('其他 · 2 g'))
  assert.ok(lines.at(-2).endsWith('其他 · 未称重'))
  assert.ok(text.includes('还剩 '+(base.length+1)+' 件 · 共 '+(base.length+2)+' 件'))
  check('filtered export includes hidden checked item, status, order and UTF-8',{digest,lines:lines.length})
  await click('remaining')
  assert.ok(await box(first).isChecked())
  await page.close()
  const reopened=await context.newPage()
  reopened.on('pageerror',e=>report.errors.push(e.message))
  await reopened.goto(entry.href)
  assert.ok(await reopened.getByRole('checkbox',{name:first,exact:true}).isChecked())
  check('reload and reopen in same profile')
  page=reopened
  const views=[]
  for(const width of [320,360,390,768])views.push(await resize(width))
  await resize(320,690)
  await snap('narrow')
  await click('new')
  views.push(await resize(320,690))
  await id('item').fill('   ')
  await page.getByRole('button',{name:'添加',exact:true}).click()
  assert.ok(await id('error').isVisible())
  await id('item').fill('轻便雨衣')
  assert.ok(await id('error').isHidden(),'The corrected item name still shows a stale validation error')
  await id('grams').fill('-4')
  await page.getByRole('button',{name:'添加',exact:true}).click()
  assert.ok(await id('entry').isVisible())
  assert.ok(!await id('grams').evaluate(e=>e.validity.valid))
  await id('grams').fill('115')
  await snap('entry')
  await click('cancel')
  assert.deepEqual(await rowNames(),ordered)
  assert.ok(views.every(view=>!view.clipped.length),JSON.stringify(views))
  check('320-768px; invalid name, negative weight and cancel', views)
  for(const name of ordered)await remove(name)
  await count(0)
  await page.reload()
  assert.deepEqual(await rowNames(),[])
  await add('备用线')
  assert.deepEqual(await rowNames(),['备用线'])
  check('empty list persists, then add')
  // Restrict fault injection to this disposable page. The checkout and browser settings are untouched.
  await page.addInitScript(()=>{
    Object.defineProperty(window, 'localStorage', {get(){throw new DOMException('Denied','SecurityError')}})
  })
  await page.reload()
  assert.match(await id('storage').innerText(),/无法保存/)
  await add('备用电池')
  assert.ok((await exportAll()).text.includes('备用电池'))
  check('simulated storage refusal warns and still exports')
  assert.deepEqual(report.external,[])
  assert.deepEqual(report.errors,[])
  check('offline with no remote requests')
  assert.equal(report.html,hash(await readFile(entry)),'Entry changed while testing. Rerun against the final artifact.')
  await writeFile(evidence('.json'), JSON.stringify(report,null,2)+'\n')
} finally {
  await browser.close()
}
