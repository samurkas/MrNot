const fs = require('node:fs');
const path = require('node:path');
const email = process.argv[2];
if (!email || !/^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}$/.test(email)) {
  throw new Error('Kullandığın herkese açık destek adresini gir: node configure-hosting.cjs EPOSTA');
}
const dir = path.join(__dirname,'public');
fs.mkdirSync(dir,{recursive:true});
for (const file of ['gizlilik.html','hesap-silme.html','privacy.html','delete-account.html','site.css']) {
  const source = fs.readFileSync(path.join(__dirname,'hosting-template',file),'utf8');
  fs.writeFileSync(path.join(dir,file),source.replaceAll('{{EMAIL}}',email));
}
