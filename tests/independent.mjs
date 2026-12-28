// Run only on a disposable, empty local Matsumoto database. Creates projects and clears test preferences.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { readFile, writeFile } from 'node:fs/promises'
import { createHash } from 'node:crypto'

const [base, confirmation] = process.argv.slice(2)
assert.equal(confirmation, '--isolated', 'Use a fresh, disposable Matsumoto instance on loopback')
const url = new URL(base)
assert.ok(url.protocol==='http:' && ['localhost','127.0.0.1','[::1]'].includes(url.hostname))
const require = createRequire(import.meta.url)
const { chromium } = require(process.env.PLAYWRIGHT_CORE || 'playwright-core')
const browser = await chromium.launch({
  headless: true,
  executablePath: process.env.CHROME || undefined,
  args: ['--disable-background-networking','--disable-sync','--no-first-run']
})
const evidence = name => new URL('../evidence/review-'+name,import.meta.url)
const results = {browser:browser.version(), checks:[], external:[], pageErrors:[]}
const record = (label, details) => {
  console.log(label,details)
  results.checks.push({label,details})
}
const viewport={width:1280,height:880}
const context=await browser.newContext({viewport, locale:'zh-CN', serviceWorkers:'block', acceptDownloads:true})
await context.route('**/*', route=>{
  const requestURL=new URL(route.request().url())
  if(requestURL.origin===url.origin) return route.continue()
  results.external.push(requestURL.origin)
  return route.abort()
})
const p=await context.newPage()
p.setDefaultTimeout(7000)
p.on('pageerror',error=>results.pageErrors.push(error.message))
const el = id => p.locator('#'+id)
const click = id => el(id).click()
const snap = async (name,fullPage=false)=>{
  await p.waitForTimeout(330)
  await p.evaluate(()=>document.fonts.ready)
  await p.screenshot({path:evidence(name+'.png').pathname,animations:'disabled',fullPage})
}
const fits = async (width,height=780)=>{
  await p.setViewportSize({width,height})
  await p.evaluate(()=>document.fonts.ready)
  const dimensions=await p.evaluate(()=>{
    const dialog=document.querySelector('dialog[open]')
    return {page:document.documentElement.scrollWidth, dialog:dialog?.scrollWidth, available:dialog?.clientWidth}
  })
  assert.ok(dimensions.page<=width+1,JSON.stringify(dimensions))
  if(dimensions.dialog) assert.ok(dimensions.dialog<=dimensions.available+1,JSON.stringify(dimensions))
}
const escape = async id=>{
  await p.keyboard.press('Escape')
  await el(id).waitFor({state:'hidden'})
}
const create = async (goal,button='createBtn')=>{
  await click(button)
  await el('idea').fill(goal)
  await p.getByRole('button',{name:'开始制作'}).click()
  await p.getByRole('heading',{name:goal,exact:true}).waitFor()
}
const ready = async ()=>{
  await p.waitForFunction(()=>{
    const image=document.getElementById('card')
    const download=document.getElementById('download')
    return image.offsetWidth>0 && image.complete && image.naturalWidth && !download.disabled
  }, null, {timeout:25000})
}
const download = async title=>{
  await ready()
  const download=p.waitForEvent('download')
  await click('download')
  const data=await readFile(await (await download).path(),'utf8')
  const report=await p.evaluate(async raw=>{
    const doc=new DOMParser().parseFromString(raw,'image/svg+xml')
    const preview=document.querySelector('#card')
    const from=decodeURIComponent(preview.currentSrc.split(',').slice(1).join(','))
    return {
      parsed:doc.documentElement.localName==='svg' && !doc.querySelector('parsererror'),
      same:from===raw,
      viewBox:doc.documentElement.getAttribute('viewBox'),
      title:[...doc.querySelectorAll('text[data-role=goal]')].map(t=>t.textContent).join('')
    }
  },data)
  assert.deepEqual(report,{parsed:true,same:true,viewBox:'0 0 720 480',title})
  return createHash('sha256').update(data).digest('hex')
}
const status = state => p.locator('#workspace[data-state="'+state+'"]').waitFor({timeout:25000})
const saved = async (interact)=>{
  const response = p.waitForResponse(r=>r.request().method()==='POST' && new URL(r.url()).pathname==='/api/action')
  await interact()
  const res=await response
  assert.ok(res.ok(),await res.text().then(t=>t.slice(0,150)))
  await res.finished()
  await p.evaluate(()=>new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve))))
}
const submit = id=>saved(()=>click(id))
const act = action=>saved(()=>p.locator('[data-action="'+action+'"]').click())
const setMemory=async enabled=>{
  if(await el('remember').isChecked()!==enabled) await submit('remember')
  assert.equal(await el('remember').isChecked(),enabled)
}
const readText = id=>el(id).innerText()
const note=async text=>{
  await el('note').fill(text)
  await saved(()=>p.getByRole('button',{name:'记下来'}).click())
  await el('records').getByText(text,{exact:false}).first().waitFor()
}
try {
  await p.goto(url.href)
  await el('connected').waitFor({state:'hidden'})
  await status('review')
  await ready()
  assert.match(await p.title(), /Matsumoto 松本/)
  await p.locator('.brand img').evaluate(img=>img.decode())
  await p.setViewportSize({width:1440,height:940})
  await p.waitForTimeout(500)
  await p.screenshot({path:new URL('../evidence/home.png',import.meta.url).pathname})
  await p.setViewportSize(viewport)
  await click('prefsBtn')
  assert.equal(await el('remember').isChecked(),false,'Expected fresh opt-in state')
  assert.ok(await el('clear').isHidden(),'This test needs empty preferences')
  await escape('prefs')
  const title='周六河畔读书会'
  await create(title)
  await status('review')
  await ready()
  assert.equal(await el('variants').locator('button').count(),3)
  assert.equal(new Set(await el('variants').locator('img').evaluateAll(nodes=>nodes.map(n=>n.src))).size,3)
  await p.waitForTimeout(1100)
  await status('review')
  await snap('desktop')
  const first=await download(title)
  await click('expand')
  assert.equal(await el('bigCard').getAttribute('src'),await el('card').getAttribute('src'))
  await escape('large')
  for(const s of await p.locator('summary').all())await s.click()
  assert.ok((await el('checks').locator('li').count())>=3)
  assert.ok((await el('events').locator('li').count())>0)
  record('B1/B2 · generated without feedback; preview matched export',{first,checks:await readText('count'),stage:await readText('stage')})
  await snap('evidence',true)
  for(const width of [768,390,360,320]) await fits(width)
  await p.evaluate(()=>scrollTo(0,0))
  await snap('narrow')
  await el('skip').evaluate(e=>e.scrollIntoView({block:'start'}))
  await snap('comparison')
  await submit('skip')
  await el('undo').waitFor()
  assert.ok(await el('skip').isHidden())
  assert.equal(await download(title),first)
  await submit('undo')
  await el('skip').waitFor()
  await click('prefsBtn')
  assert.ok(await el('clear').isHidden())
  await fits(320)
  await p.keyboard.press('Tab')
  assert.ok(await el('prefs').evaluate(d=>d.contains(document.activeElement)))
  await setMemory(true)
  await escape('prefs')
  await fits(1280,880)
  await saved(()=>el('variants').locator('button[aria-pressed=false]').last().click())
  const picked=await download(title)
  assert.notEqual(first,picked)
  await click('prefsBtn')
  record('B3 · skip, undo, pick distinct design',{picked,records:await readText('records')})
  await escape('prefs')
  await submit('undo')
  await click('prefsBtn')
  assert.ok(await el('clear').isHidden())
  record('B5 · after undo',await readText('records'))
  const old='我喜欢海报风格'
  const correction='改用简约风格，多留白'
  await note(old)
  await note(correction)
  await snap('preferences',false)
  const oldRow=el('records').locator('li').filter({hasText:old})
  if(await oldRow.count())await saved(()=>oldRow.first().getByRole('button').click())
  assert.ok(!(await readText('records')).includes(old))
  await escape('prefs')
  await p.reload()
  await el('connected').waitFor({state:'hidden'})
  await click('prefsBtn')
  assert.ok((await readText('records')).includes(correction))
  assert.ok(!(await readText('records')).includes(old))
  await escape('prefs')
  await saved(()=>el('variants').locator('button').nth(1).click())
  await click('prefsBtn')
  assert.ok((await readText('records')).includes('几何海报'))
  await escape('prefs')
  await create('周四音乐会')
  await status('review')
  assert.match(await readText('edition'),/^B/)
  record('B5 · opt-in carried B to a fresh project',await readText('preference'))
  await click('projectsBtn')
  await el('projectList').getByRole('button').filter({hasText:title}).first().click()
  await p.getByRole('heading',{name:title,exact:true}).waitFor()
  await click('prefsBtn')
  await setMemory(false)
  const retained=await readText('records')
  record('B5 · explicit correction after refresh, then disabled',{retained})
  await escape('prefs')
  await saved(()=>el('variants').locator('button').nth(2).click())
  await click('prefsBtn')
  const frozen=await readText('records')
  await escape('prefs')
  if(frozen!==retained){
    await click('prefsBtn')
    p.once('dialog',d=>d.accept())
    await submit('clear')
    await escape('prefs')
  }
  assert.equal(frozen,retained,'Disabled memory changed on a new selection in the same project')
  record('B6 · same project reselection while memory off', 'saved choice unchanged')
  const second='山间晚餐与音乐'
  await create(second)
  await status('review')
  assert.match(await readText('edition'),/^A/)
  await ready()
  await saved(()=>el('variants').locator('button[aria-pressed=false]').first().click())
  await click('prefsBtn')
  assert.equal(await readText('records'),retained)
  p.once('dialog',d=>d.dismiss())
  await click('clear')
  assert.equal(await readText('records'),retained)
  p.once('dialog',d=>d.accept())
  await submit('clear')
  await el('clear').waitFor({state:'hidden'})
  await escape('prefs')
  await p.reload()
  await el('connected').waitFor({state:'hidden'})
  await click('prefsBtn')
  assert.ok(await el('clear').isHidden())
  assert.equal(await el('remember').isChecked(),false)
  await escape('prefs')
  await click('projectsBtn')
  await el('projectList').getByRole('button').filter({hasText:title}).first().click()
  await ready()
  const before=await download(title)
  record('B6 · disabled across projects, cancel clear, confirm clear, retained previous export',{before})
  await p.route('**/api/action',r=>r.abort('failed'),{times:1})
  await p.locator('[data-action=bad]').click()
  await el('notice').waitFor()
  assert.equal(await download(title),before)
  record('B4 · interrupted before write, previous result intact',await readText('notice'))
  assert.match(await readText('notice'),/连接|网络|确认/)
  await snap('interrupted')
  await act('bad')
  await status('review')
  const after=await download(title)
  assert.notEqual(before,after)
  await submit('pauseBtn')
  await status('paused')
  await p.waitForTimeout(1300)
  await status('paused')
  await submit('pauseBtn')
  await status('review')
  record('B4 · retry, pause across poll, resume',{after})
  await act('good')
  await status('done')
  await el('notice').waitFor({state:'hidden'})
  await snap('done')
  // A real create request reaches the local server. Drop its response only.
  const task='周末林间写生 👩‍🎨'
  await click('projectsBtn')
  const count=await el('projectList').locator('button').count()
  await escape('projects')
  let committed=false
  await p.route('**/api/action',async r=>{
    const response=await r.fetch()
    committed=response.ok()
    await r.abort('failed')
  },{times:1})
  await click('createBtn')
  await el('idea').fill(task)
  await p.getByRole('button',{name:'开始制作'}).click()
  await el('notice').waitFor()
  assert.ok(committed)
  assert.equal(await el('idea').inputValue(),task)
  await saved(()=>p.getByRole('button',{name:'开始制作'}).click())
  await status('review')
  await click('projectsBtn')
  assert.equal(await el('projectList').locator('button').count(),count+1)
  await escape('projects')
  record('B4 · lost acknowledgement after create; retried in same form','one project')
  record('B2 · ZWJ title retained in SVG',await download(task))
  assert.deepEqual(results.external,[])
  assert.deepEqual(results.pageErrors,[])
  record('B7 · keyboard navigation and no page overflow',[320,360,390,768,1280])
} catch(error) {
  console.error(await p.locator('body').innerText())
  await snap('interrupted-test').catch(()=>{})
  throw error
} finally {
  await writeFile(evidence('session.json'),JSON.stringify(results,null,2)+'\n')
  await browser.close()
}
