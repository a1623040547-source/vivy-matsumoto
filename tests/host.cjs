const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict')
const root=process.argv[2]||'.lab/host'
const kit=['environment','workspace','extensions','operations','toolkit','skills'].map(n=>fs.readFileSync(root+'/application/evolution/'+n+'.js','utf8')).join('\n')
const path='application/skills/product_studio/'
const source=Object.fromEntries(fs.readdirSync(path).map(f=>[path+f,fs.readFileSync(path+f,'utf8')]))
const skill=vm.runInNewContext(kit+'\nskillPackage(source,"product_studio")',{source})
skill.validate()
assert.equal(skill.resource('workflow').entries.length,3)
assert.equal(skill.run('next_step',{checkpoint:'{"next":"review","history":[1]}'},source),'review')
assert.throws(()=>skill.run('next_step',{checkpoint:'{}'},source))
console.log("PASS package validation, workflow, next_step, missing checkpoint field")
const intelligence=['recall','context','workflow','project','evidence','controller','interruption','verification','goals','agent','replay','resources','skills','actions'].map(n=>fs.readFileSync(root+'/application/intelligence/'+n+'.js','utf8')).join('\n')
const namespace='product_studio'
const catalog={...JSON.parse(source[path+'skill.json']),tools:['next_step'],resources:skill.info.resources}
const harness={source,catalog,call:(type,request)=>{
  assert.equal(type,'skill')
  assert.equal(request.namespace,namespace)
  if(request.action==='resource')return {ok:true,resource:skill.resource(request.name)}
  assert.equal(request.action,'assets')
  return {ok:true,assets:source,source:{}}
}}
const agent=vm.runInNewContext(kit+'\n'+intelligence+'\nsession={state:skillState({skills:[catalog]}),projectId:"fixture"};({session,skillAction:a=>environment.invoke({op:"skill",...a})})',harness)
const invoke=agent.skillAction
assert.equal(invoke({action:'list'}).skills[0].tools[0],'next_step')
assert.equal(invoke({action:'resource',namespace,name:'workflow'}).total,3)
const request={action:'run',namespace,name:'next_step',args:{checkpoint:'{"next":"verify"}'}}
assert.equal(invoke(request).result,'verify')
agent.session.state.skills[0].version='0.0.1'
assert.throws(()=>invoke(request),/version changed/)
agent.session.state.skills=[]
assert.throws(()=>invoke(request),/No installed/)
console.log('PASS active skillAction list, resource, run, version mismatch and removal with fixture asset bridge')
