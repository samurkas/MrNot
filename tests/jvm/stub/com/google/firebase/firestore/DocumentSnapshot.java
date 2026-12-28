package com.google.firebase.firestore;
import java.util.*;
/** Yalnızca bilgisayardaki testler için; uygulamaya girmez. */
public class DocumentSnapshot {
    private final String id;private final Map<String,Object> data;
    public DocumentSnapshot(String id,Map<String,Object> data){this.id=id;this.data=data;}
    public String getId(){return id;}
    public String getString(String k){return (String)data.get(k);}
    public Map<String,Object> getData(){return new HashMap<>(data);}
}
