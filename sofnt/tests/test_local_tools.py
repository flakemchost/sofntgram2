"""Host checks for the Java helpers, generated hooks and translations."""
from pathlib import Path
import ast
import re
import subprocess
import tempfile
import xml.etree.ElementTree as ET

base=Path(__file__).resolve().parents[1]
java=base.parent/'overlay/TMessagesProj/src/main/java/com/sofnt/messenger/ui'

def test_resources():
    names=set()
    for name in ('ChatTags','ContactLog','NumberSheet','SofntProfileExtras','SofntSectionActivity'):
        names.update(re.findall(r'R.string.(Sofnt(?:Numbers|Tags|Log)\w*)',(java/(name+'.java')).read_text()))
    assert len(names)==31
    for lang in ('en','ru'):
        lines=(base/('strings_'+lang+'.xml')).read_text().splitlines()
        for name in names:
            row,=[line for line in lines if f'name="{name}"' in line]
            assert ET.fromstring(row).text

def test_hooks():
    src=(base/'prepare.py').read_text()
    ast.parse(src)
    code=src[src.index('for event, method in (("Resume"'):src.index('# ---',src.index('for event, method in (("Resume"'))]
    state={'profile':'        DisplayResolver.Value v = DisplayResolver.phone(user.id, own, user.phone);\n',
           'launch':'        com.sofnt.messenger.ui.SofntThemeRuntime.onResume(this);\n        com.sofnt.messenger.ui.SofntThemeRuntime.onPause();\n'}
    def patch(path,old,new,marker):
        if new not in state[path]:
            assert state[path].count(old)==1
            state[path]=state[path].replace(old,new)
    for i in range(2):
        exec(code,dict(PA='profile',LA2='launch',patch=patch))
    assert state['launch'].count('ContactLog.')==2
    assert state['profile'].count('NumberSheet.open')==1

def test_logic():
    def method(file,name):
        src=(java/(file+'.java')).read_text()
        start=src.index('    static String '+name+'(')
        return src[start:src.index('\n    }',start)+6]
    src='import java.util.*; class LocalChecks {\n'+method('ChatTags','clean')+'\n'+method('ContactLog','record')+r'''
    public static void main(String[] args) {
        assert clean(" Work, , Work, дом\nдом").equals("Work, дом");
        assert clean(" , ").isEmpty();
        String log=record("",true,100);
        assert record(log,true,120).equals(log);
        assert record(log,false,130).equals("0:130\n1:100");
        for(int i=0;i<300;i++) log=record(log,i%2==0,140+i);
        assert log.split("\n").length==100;
    }
}'''
    with tempfile.TemporaryDirectory() as tmp:
        p=Path(tmp)/'LocalChecks.java'
        p.write_text(src)
        subprocess.run(['java','-ea',str(p)],check=True)
if __name__=='__main__':
    test_resources()
    test_hooks()
    test_logic()
    print('Local tools OK')
