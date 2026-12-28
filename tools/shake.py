import os,re,sys,collections
def shake(root,roots,keep_strings=True,verbose=True):
    files={}
    for d,_,fs in os.walk(root):
        for f in fs:
            if f.endswith('.smali'): p=os.path.join(d,f); files[os.path.relpath(p,root)[:-6]]=p
    T=re.compile(r'L([\w/$\-]+);'); Q=re.compile(r'const-string(?:/jumbo)? \w+, "((?:[\w$]+\.){2,}[\w$]+)"')
    todo=[c for c in files if any(c.startswith(r) for r in roots)]; seen=set(todo); why={}
    while todo:
        c=todo.pop(); s=open(files[c]).read(); refs=set(T.findall(s))
        if keep_strings: refs|={x.replace('.','/') for x in Q.findall(s)}
        for r in refs:
            if r in files and r not in seen: seen.add(r); why[r]=c; todo.append(r)
    gone=[c for c in files if c not in seen]
    if verbose:
        n=collections.Counter('/'.join(c.split('/')[:3]) for c in seen); print('classi tenute',len(seen),'tolte',len(gone)); print(n.most_common(14))
    return files,seen,gone,why
if __name__=='__main__':
    f,seen,gone,why=shake(sys.argv[1],('io/github/damienllado/','io/github/muntashirakon/','org/conscrypt/','android/sun/'))
    for r in [x for x in seen if x.startswith(('org/bouncycastle','kotlin'))][:400:12]: print(r,'<-',why.get(r))
