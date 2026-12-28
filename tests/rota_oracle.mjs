// Independent exhaustive reference for a single week. Empty days must be marked -1.
import assert from 'node:assert/strict'
export function oracle(availability){
  assert(availability.length<=4)
  const candidates=Array.from({length:7},(_,d)=>availability.flatMap((a,i)=>a[d]==='1'?[i]:[]))
  const load=availability.map(()=>0)
  function search(d){
    if(d===7)return load.reduce((a,n)=>a+n*n,0)
    if(!candidates[d].length)return search(d+1)
    let best=Infinity
    for(const i of candidates[d]){
      load[i]++
      best=Math.min(best,search(d+1))
      load[i]--
    }
    return best
  }
  return {gaps:candidates.filter(a=>!a.length).length,squares:search(0)}
}
export function verify(availability,actual){
  assert.equal(actual.length,7)
  const counts=availability.map(()=>0)
  for(const [day,index] of actual.entries())if(index!==-1){
    assert.equal(availability[index]?.[day],'1')
    counts[index]++
  }
  assert.deepEqual({gaps:actual.filter(i=>i===-1).length,squares:counts.reduce((a,n)=>a+n*n,0)},oracle(availability))
}
assert.deepEqual(oracle(['1100000','1111111','1111111']),{gaps:0,squares:17})
assert.deepEqual(oracle(['1000000','0111000','0000111']),{gaps:0,squares:19})
assert.deepEqual(oracle([]),{gaps:7,squares:0})
