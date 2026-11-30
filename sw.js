const SHARE_TTL=60*60*1000;
async function cleanShares(){
 const cache=await caches.open('true-detector-shares-v1');
 for(const request of await cache.keys()){
  const response=await cache.match(request);
  const created=Number(response?.headers.get('X-Shared-At')||0);
  if(!created || Date.now()-created>SHARE_TTL)await cache.delete(request);
 }
}
self.addEventListener('install', e => e.waitUntil(self.skipWaiting()));
self.addEventListener('activate', e => e.waitUntil(Promise.all([self.clients.claim(),cleanShares()])));
self.addEventListener('fetch', e => {
  const url = new URL(e.request.url);
  if (e.request.method === 'GET') {
    if (e.request.cache === 'only-if-cached' && e.request.mode !== 'same-origin') return;
    e.respondWith((async()=>{
      const response=await fetch(e.request);
      if(response.type==='opaque'||response.type==='opaqueredirect'||response.status===0)return response;
      const headers=new Headers(response.headers);
      headers.set('Cross-Origin-Opener-Policy','same-origin');
      headers.set('Cross-Origin-Embedder-Policy','credentialless');
      return new Response(response.body,{status:response.status,statusText:response.statusText,headers});
    })());
    return;
  }
  if (e.request.method !== 'POST' || !['share-audio','share-media'].some(p => url.href === new URL(p,self.registration.scope).href)) return;
  e.respondWith((async () => {
    try {
      await cleanShares();
      const form = await e.request.formData();
      const file = form.get('media') || form.get('audio');
      if (!(file instanceof File) || !file.size) throw new Error('Empty file');
      const id = crypto.randomUUID();
      const cache = await caches.open('true-detector-shares-v1');
      const key = new URL('shared/'+id,self.registration.scope);
      await cache.put(key.href,new Response(file,{headers:{'Content-Type':file.type || 'application/octet-stream','X-File-Name':encodeURIComponent(file.name),'X-Shared-At':String(Date.now())}}));
      return Response.redirect(new URL('index.html?shared='+id,self.registration.scope).href,303);
    } catch (error) {
      return Response.redirect(new URL('index.html?shareError=1',self.registration.scope).href,303);
    }
  })());
});
