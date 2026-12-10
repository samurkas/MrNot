// Run only after confirming the request via the address on the Firebase account.
const { initializeApp, applicationDefault } = require('firebase-admin/app');
const { getAuth } = require('firebase-admin/auth');
const { getFirestore, Timestamp } = require('firebase-admin/firestore');
const [mode, uid] = process.argv.slice(2);
if (!['inspect', 'delete', 'cleanup'].includes(mode) || !uid || uid.includes('/')) {
  throw new Error('Usage: node delete-account.cjs inspect|delete|cleanup UID');
}
initializeApp({ credential: applicationDefault(), projectId: 'mrnot-dd4e8' });
const auth = getAuth(), db = getFirestore();
const lock = db.collection('deletionLocks').doc(uid);
async function user() {
  try { return await auth.getUser(uid); }
  catch (e) { if (e.code === 'auth/user-not-found') return null; throw e; }
}
async function run() {
  const account = await user();
  if (mode === 'inspect') {
    console.log(account ? { uid, email: account.email, disabled: account.disabled } : 'Hesap bulunamadı.');
    return;
  }
  const previous = await lock.get();
  if (mode === 'cleanup') {
    if (!previous.exists) return;
    if (account || !previous.get('finished') || Date.now() - previous.get('finished').toMillis() < 7200000)
      throw new Error('Silme tamamlandıktan en az iki saat sonra tekrar deneyin.');
    await lock.delete();
    return;
  }
  if (!account && !previous.exists) throw new Error('Hesap bulunamadı. UID değerini kontrol edin.');
  if (!previous.exists) await lock.create({ started: Timestamp.now() });
  if (account) {
    await auth.updateUser(uid, { disabled: true });
    await auth.revokeRefreshTokens(uid);
  }
  // Include former members and deleted post parents when removing contributions.
  for (const team of await db.collection('teams').listDocuments()) {
    const teamData = await team.get();
    if (teamData.get('owner') === uid) {
      await db.recursiveDelete(team);
      continue;
    }
    const { FieldValue } = require('firebase-admin/firestore');
    const joined = teamData.get('joined') || {};
    const email = (account && account.email) || joined[uid];
    const cleanup = {};
    if ((teamData.get('members') || []).includes(uid)) cleanup.members = FieldValue.arrayRemove(uid);
    if (uid in joined) cleanup[`joined.${uid}`] = FieldValue.delete();
    if (email && (teamData.get('invited') || []).includes(email.toLowerCase()))
      cleanup.invited = FieldValue.arrayRemove(email.toLowerCase());
    if (Object.keys(cleanup).length) await team.update(cleanup);
    for (const report of (await team.collection('reports').where('reporter','==',uid).get()).docs)
      await report.ref.delete();
    for (const post of await team.collection('posts').listDocuments()) {
      const entry = await post.get();
      if (!entry.exists || entry.get('author') === uid) {
        await db.recursiveDelete(post);
        continue;
      }
      await post.collection('votes').doc(uid).delete();
      for (const reply of (await post.collection('comments').where('author','==',uid).get()).docs)
        await reply.ref.delete();
    }
  }
  await db.recursiveDelete(db.collection('users').doc(uid));
  if (account) await auth.deleteUser(uid);
  await lock.set({finished: Timestamp.now()});
  console.log('Hesap ve Firestore defteri silindi. İki saat sonra cleanup çalıştırın.');
}
run().catch(e => { console.error(e.message); process.exitCode = 1; });
