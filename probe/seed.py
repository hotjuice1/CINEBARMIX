"""Assemble a fail-closed allowlist from reviewed artifacts. Never trust a new resolution automatically."""
import hashlib
from pathlib import Path
import xml.etree.ElementTree as ET
from provenance import read, CENTRAL, MIRROR

source = Path('input/candidate.xml')
assert hashlib.sha256(source.read_bytes()).hexdigest() == '04c81054ecfa0b1cedf5d2f8559ad4689e992b4e79c32b668cf30b2762c797b6'
tree = ET.parse(source)
ns = '{https://schema.gradle.org/dependency-verification}'
ET.register_namespace('',ns[1:-1])
ET.register_namespace('xsi','http://www.w3.org/2001/XMLSchema-instance')
components = tree.find(ns+'components')
# Revoke the old artifacts. A request for any removed checksum will fail strict verification.
for c in list(components):
    g,n,v = [c.attrib[k] for k in ('group','name','version')]
    if (g == 'io.netty' or (n=='guava' and v in ('32.0.1-jre','33.3.1-jre')) or
        (n in ('protobuf-java','protobuf-kotlin') and v=='3.24.4') or
        (n=='bcprov-jdk18on' and v=='1.79')):
        components.remove(c)
for c in ET.parse('gradle/verification-metadata.xml').findall('.//'+ns+'component'):
    if c.attrib['group']=='io.netty' and c.attrib['version']=='4.1.142.Final':
        components.append(c)
p=ET.SubElement(components,ns+'component',group='com.google.protobuf',name='protobuf-kotlin',version='3.25.8')
for ext in ('jar','pom'):
    name='protobuf-kotlin-3.25.8.'+ext
    path='com/google/protobuf/protobuf-kotlin/3.25.8/'+name
    digest=hashlib.sha256(read(CENTRAL+path)).hexdigest()
    assert digest==hashlib.sha256(read(MIRROR+path)).hexdigest()
    ET.SubElement(ET.SubElement(p,ns+'artifact',name=name),ns+'sha256',value=digest,origin='Central and Google mirror')
components[:]=sorted(components,key=lambda x:tuple(x.attrib[k] for k in ('group','name','version')))
ET.indent(tree,space='   ')
tree.write('evidence/verification-metadata.xml',encoding='UTF-8',xml_declaration=True)
