const paths={
 layers:'<path d="m12 3 9 5-9 5-9-5 9-5Z"/><path d="m3 12 9 5 9-5M3 16l9 5 9-5"/>',
 desk:'<rect x="3" y="3.5" width="18" height="17" rx="3"/><path d="M3 10.5h18m-11 0v10"/>',
 notes:'<path d="M15.5 3H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7.5L15.5 3Z"/><path d="M15 3v5h5M8 12h8m-8 4h6"/>',
 tasks:'<rect x="3" y="3.5" width="18" height="17" rx="3"/><path d="m6.5 9 1.3 1.3 2.2-2.5M13 9h4m-10.5 6 1.3 1.3L10 13.8M13 15h4"/>',
 vault:'<rect x="4" y="10" width="16" height="11" rx="3"/><path d="M8 10V7a4 4 0 1 1 8 0v3m-4 4v3"/>',
 unlock:'<rect x="4" y="10" width="16" height="11" rx="3"/><path d="M8 10V7a4 4 0 0 1 7.5-2m-3.5 9v3"/>',
 search:'<circle cx="10.3" cy="10.3" r="6.4"/><path d="m15 15 5 5"/>',
 team:'<circle cx="9" cy="8.5" r="3"/><path d="M3 19a6 6 0 0 1 12 0M15.5 5.8a3 3 0 0 1 0 5.4M17.5 14a6 6 0 0 1 3.5 5"/>',
 profile:'<circle cx="12" cy="8" r="3.2"/><path d="M5 20a7 7 0 0 1 14 0"/>',
 plus:'<path d="M12 5v14M5 12h14"/>', check:'<path d="m4.5 12 5 5L20 6.5"/>',
 cross:'<path d="m6 6 12 12M18 6 6 18"/>', back:'<path d="m14.5 5-7 7 7 7"/>',
 right:'<path d="m9 5 7 7-7 7"/>',arrow:'<path d="M5 12h14m-5-5 5 5-5 5"/>',upRight:'<path d="M6 18 18 6M7 6h11v11"/>',
 edit:'<path d="m14.8 5.5 3.7 3.7M4 20l4.4-.9L20 7.5a2.6 2.6 0 0 0-3.6-3.6L4.9 15.6 4 20Z"/>',
 listPlus:'<path d="M4 6h12M4 11h8m-8 5h6m7-4v8m-4-4h8"/>', calendar:'<rect x="3" y="5" width="18" height="16" rx="3"/><path d="M7 3v4m10-4v4M3 10h18"/>',
 pin:'<path d="m8 3 9 0-1.5 5 3 4v2H5.5v-2l3-4L8 3Zm4 11v7"/>',
 clock:'<circle cx="12" cy="12" r="8.7"/><path d="M12 7v5l3 2"/>',
 widget:'<rect x="3" y="3" width="8" height="8" rx="2"/><rect x="14" y="3" width="7" height="8" rx="2"/><rect x="3" y="14" width="18" height="7" rx="2"/>',
 fingerprint:'<path d="M4 11a8 8 0 1 1 16 0M7 13v-2a5 5 0 0 1 10 0c0 4-.5 7-2 10m-4.5-1c1.5-3 2-6.5 2-9M5.5 17c1-1.5 1.5-3 1.5-5m10 5c1-.5 2-2.5 2.5-4"/>',
 wave:'<path d="M2 13h4l3-7 5 13 3-9 2 3h3"/>',logout:'<path d="M10 4H5v16h5m-1-8h12m-5-4 4 4-4 4"/>',
 trash:'<path d="M3 6h18M9 6V3h6v3M6 6l1 14h10l1-14m-8 4v6m4-6v6"/>',
 cube:'<path d="m12 2 9 5v10l-9 5-9-5V7l9-5Zm0 20V12M3 7l9 5 9-5"/>',flag:'<path d="M5 21V4m0 1c6-4 8 4 15 0v9c-7 4-9-4-15 0"/>',
 feather:'<path d="M4 20 15 9m-7 8 5 .1C20 16 20.8 7 20 3.8 12 3 4 7 5.6 15.6L8 17Z"/>',
 notebook:'<rect x="5" y="3" width="15" height="18" rx="2.5"/><path d="M9 3v18M3.5 7H6m-2.5 5H6m-2.5 5H6m6-9h4"/>',
 inbox:'<path d="m4 7 2-3h12l2 3 2 10v3H2v-3L4 7Z"/><path d="M3 14h5l2 3h4l2-3h5"/>',
 type:'<path d="M4 7V4h16v3M12 4v16m-4 0h8"/>',shield:'<path d="m12 3 8 3v5c0 4.5-3 7.8-8 10-5-2.2-8-5.5-8-10V6l8-3Z"/><path d="m8.5 12 2.5 2.5 4.7-5"/>'
};
function ico(n,s=24){return '<svg aria-hidden="true" class="ico" width="'+s+'" height="'+s+'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round">'+(paths[n]||'')+'</svg>'}
function logo(){return '<svg aria-hidden="true" width="29" height="30" viewBox="0 0 32 32"><path fill="#609E84" d="M1 20.4 16 12l15 8.4L16 29z"/><path fill="#DFC8A0" d="M1 15.8 16 7.4l15 8.4L16 24.3z"/><path fill="#B9F5CE" d="M1 11.2 16 2.7l15 8.5L16 19.7z"/></svg>'}
function gMark(){return '<svg aria-hidden="true" width="19" height="19" viewBox="0 0 48 48"><path fill="#4285F4" d="M43.6 24.5c0-1.4-.1-2.7-.4-4H24v7.7h11a9.5 9.5 0 0 1-4.1 6.2v5.1h6.6c3.9-3.5 6.1-8.6 6.1-15z"/><path fill="#34A853" d="M24 44c5.5 0 10.1-1.8 13.5-4.9l-6.6-5.1c-1.8 1.2-4.2 1.9-6.9 1.9-5.3 0-9.9-3.6-11.5-8.5H5.7v5.3A20.4 20.4 0 0 0 24 44z"/><path fill="#FBBC05" d="M12.5 27.4a12.2 12.2 0 0 1 0-7.3v-5.3H5.7a20 20 0 0 0 0 17.9z"/><path fill="#EA4335" d="M24 11.8c3.1 0 5.7 1.1 7.7 3l5.8-5.8A19.4 19.4 0 0 0 24 3.6a20.4 20.4 0 0 0-18.3 11.2l6.8 5.3c1.6-4.9 6.2-8.3 11.5-8.3z"/></svg>'}
