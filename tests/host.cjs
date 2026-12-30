const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict')
const root=process.argv[2]||'.lab/host'
const kit=['environment','workspace','extensions','operations','toolkit','skills'].map(n=>fs.readFileSync(root+'/application/evolution/'+n+'.js','utf8')).join('\n')
const readAsset=p=>p.endsWith('.png')?'base64:'+fs.readFileSync(p,'base64'):fs.readFileSync(p,'utf8')
const path='application/skills/matsumoto/'
const source=Object.fromEntries(fs.readdirSync(path,{recursive:true}).filter(f=>!f.startsWith('skills/')&&fs.statSync(path+f).isFile()).map(f=>[path+f,readAsset(path+f)]))
const skill=vm.runInNewContext(kit+'\nskillPackage(source,"matsumoto")',{source})
skill.validate()
assert.equal(skill.resource('workflow').entries.length,3)
assert.equal(skill.run('next_step',{checkpoint:'{"next":"review","history":[1]}'},source),'review')
assert.throws(()=>skill.run('next_step',{checkpoint:'{}'},source))
console.log("PASS package validation, workflow, next_step, missing checkpoint field")
const intelligence=['recall','context','workflow','project','evidence','controller','interruption','verification','goals','agent','replay','resources','skills','actions'].map(n=>fs.readFileSync(root+'/application/intelligence/'+n+'.js','utf8')).join('\n')
const namespace='matsumoto'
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
const folder='application/skills/'
const combined={...source}, nested={...source}
for(const id of ['matsu_lens','matsu_proof']){
  const dir=path+'skills/'+id+'/'
  for(const f of fs.readdirSync(dir,{recursive:true})){
    if(fs.statSync(dir+f).isFile())combined[folder+id+'/'+f]=nested[dir+f]=readAsset(dir+f)
  }
}
const graph=vm.runInNewContext(kit+'\n({validate:skillCatalog,scope:scopedSkillFiles})')
assert.equal(graph.validate(combined).length,3)
assert.equal(graph.validate(nested).length,3)
assert.deepEqual(Object.keys(graph.scope(nested,'matsumoto')).sort(),Object.keys(source).sort())
for(const id of ['matsu_lens','matsu_proof']){
  const dir=path+'skills/'+id+'/'
  const files=graph.scope(nested,id)
  assert.deepEqual(Object.keys(files).sort(),Object.keys(nested).filter(k=>k.startsWith(dir)).sort())
  assert.equal(vm.runInNewContext(kit+'\nskillPackage(childSource,id).resource("method").entries.length',{childSource:files,id}),
    JSON.parse(files[dir+'method.json']).entries.length)
}
assert.throws(()=>graph.validate({...nested,...combined}),/Duplicate Skill id/)
assert.throws(()=>graph.validate(source),/Missing Skill member/)
const convert=vm.runInNewContext(kit+'\n'+intelligence+'\nskillRequest')
const lens=JSON.parse(combined[folder+'matsu_lens/skill.json'])
const scopeRequest=extra=>convert(lens.id,'scope',lens.actionSpecs.scope,{
  need:'automation',basis:'explicit',impact:'external',...extra
})
assert.equal(scopeRequest({}).outcome,undefined)
for(const outcome of ['act','reuse','explore'])assert.equal(scopeRequest({outcome}).outcome,outcome)
assert.equal(scopeRequest({outcome:'act',gap:'direction'}).gap,'direction')
const normalized=convert(lens.id,'compare',lens.actionSpecs.compare,{a:'A',b:'B',c:'C',skip:true,undo:false,continues:true})
assert.equal(normalized.undo,'false')
assert.equal(normalized.skip,'true')
console.log('PASS three-Skill composition, missing child rejection, Worker Boolean serialization')
const report=JSON.parse(combined[path+'skill.json']).actionSpecs.report
const basic={revision:0,goal:'divide',result:'even',next:'try',evidence:'checked',a:'one',b:'two',c:'three'}
const sendReport=data=>convert('matsumoto','report',report,data)
assert.equal(sendReport(basic).revision,'0')
assert.equal(sendReport(basic).split,undefined)
const split='5|A:2:2|B:4:3'
assert.equal(sendReport({...basic,split}).split,split)
assert.throws(()=>sendReport({...basic,split:'wrong\nshape'}))
console.log('PASS optional split, initial revision and single-line transport')
for(const [id,title,route,action] of [
  ['matsu_lens','Product discovery','discovery','scope'],
  ['matsu_proof','Delivery review','delivery','readback']]){
  const role=JSON.parse(combined[folder+id+'/skill.json'])
  assert.equal(role.name,title)
  assert.equal(role.ui.home,route)
  const pack=vm.runInNewContext(kit+'\nskillPackage(combined,id)',{combined,id})
  pack.validate()
  const resource=pack.resource('method')
  const methods=id==='matsu_lens'?['choice','entry','reuse']:['capacity','controls','interval','revision','status']
  assert.equal(resource.entries.length,methods.length)
  const read=vm.runInNewContext(kit+'\n'+intelligence+'\nsession={state:skillState({skills:[role]}),projectId:"fixture"}; a=>skillResource(a,session.state.skills[0])',{role,call:()=>({ok:true,resource})})
  for(const key of methods){
    const result=read({namespace:id,name:'method',query:'@'+key+':',limit:1})
    assert.equal(result.total,1)
    assert.ok(result.entries[0].title.startsWith('@'+key+': '))
  }
  assert.equal(read({namespace:id,name:'method',query:'@summary_only'}).total,0)
  assert.equal(role.actionSpecs[action].effect,'read')
  const child=vm.runInNewContext(kit+'\n'+intelligence+'\nsession={state:skillState({skills:[role]}),projectId:"fixture"};a=>environment.invoke({op:"skill",...a})',{role})
  const listing=child({action:'list'}).skills[0]
  assert.equal(listing.id,id)
  assert.ok(listing.actions.includes(action))
  assert.equal(child({action:'describe',namespace:id,name:action}).name,action)
}
console.log('PASS independent product and review discovery, methods and active actions')
const memory=JSON.parse(combined[path+'skill.json']).actionSpecs
const proof=JSON.parse(combined[folder+'matsu_proof/skill.json']).actionSpecs
const saved=convert('matsumoto','record',memory.record,{topic:'format',quote:'plain text',previous:0})
assert.equal(saved.previous,'0')
assert.throws(()=>convert('matsumoto','record',memory.record,{topic:'format',quote:'plain text'}))
assert.equal(memory.recall.effect,'read')
assert.equal(proof.quantity.effect,'read')
const checked=convert('matsu_proof','quantity',proof.quantity,{count:3,cap:20,total:51,items:'17,17,17'})
assert.equal(checked.total,'51')
assert.equal(checked.items,undefined)
const audit=convert('matsu_proof','quantity',proof.quantity,{path:'plan.csv',count:3,cap:20,expected_sum:51,previous:'a'.repeat(64)})
assert.equal(audit.expected_sum,'51')
assert.equal(audit.previous,'a'.repeat(64))
console.log('PASS scoped notes CAS, read-only recall and quantitative input boundary')
