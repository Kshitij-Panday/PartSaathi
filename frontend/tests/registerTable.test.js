import test from "node:test";
import assert from "node:assert/strict";
import { heading, extractTable, reviewRows, reviewedCsv, mappingIssue } from "../src/services/registerTable.js";

// Synthetic OCR regions, not accuracy measurements or real handwriting.
function token(text, x, y, score = .98, slope = 0) {
  const width = text.length * 9;
  return { text, score, poly: [[x,y],[x+width,y],[x+width,y+20],[x,y+20]]
    .map(([a,b]) => [a, b + slope*a]) };
}
function fixture(rows, slope = 0) {
  return rows.flatMap((row, i) => row.map((v,j) => token(v, j*200, i*46, .98, slope))).reverse();
}
const clean = [["Item No","Item Description","Make","Qty","Rate","Bore"],
  ["6205-2RS","Pump bearing","SKF","12","420","25 mm"],
  ["6206-ZZ","Motor bearing","NTN","7","350","30 mm"]];

test("printed register keeps manufacturers and unknown specifications",()=>{
  const table=extractTable(fixture(clean));
  assert.equal(table.rows.length,2);
  const rows=reviewRows(table);
  assert.equal(rows[0].values.description,"Pump bearing");
  assert.equal(rows[1].values.manufacturer,"NTN");
  assert.equal(JSON.parse(rows[0].values.specifications).Bore,"25 mm");
});
test("skew and shuffled detections keep row associations",()=>{
  for (const slope of [.06,-.07]) {
    const rows=reviewRows(extractTable(fixture(clean,slope)));
    assert.deepEqual(rows.map(row=>[row.values.partNumber,row.values.quantity]),[["6205-2RS","12"],["6206-ZZ","7"]]);
  }
});
test("irregular row with missing quantity does not steal the price",()=>{
  const table=extractTable(fixture([clean[0],["0012","","","", "80",""],clean[2]]));
  const row=reviewRows(table)[0];
  assert.equal(row.values.partNumber,"0012");
  assert.equal(row.values.price,"80");
  assert.deepEqual(row.errors,["Check quantity"]);
  table.rows[0].selected=true;
  assert.throws(()=>reviewedCsv(table,{}));
});
test("multiple regions in a description stay in the same cell and require review",()=>{
  const table=extractTable([...fixture([clean[0],["AX-45","Pump","SKF","12","420",""]]),token("bearing",255,47)]);
  assert.equal(reviewRows(table)[0].values.description,"Pump bearing");
  assert.ok(reviewRows(table)[0].uncertain);
});
test("no header keeps the first row and supports manual mapping",()=>{
  const table=extractTable(fixture(clean.slice(1)));
  assert.equal(table.headerLine,0);
  assert.ok(mappingIssue(table.columns));
  assert.equal(table.rows.length,2);
  table.columns[0].field="partNumber";
  table.columns[3].field="quantity";
  assert.equal(mappingIssue(table.columns),"");
});
test("alternate layouts and split heading regions",()=>{
  const table=extractTable([token("Closing",10,0),token("Stock",80,0),token("P/N",260,0),
    token("10",8,43),token("X-998",250,40)]);
  assert.equal(reviewRows(table)[0].values.quantity,"10");
  assert.equal(reviewRows(table)[0].values.partNumber,"X-998");
});
test("aliases cover register fields and changing column order",()=>{
  for (const [field, labels] of Object.entries({
    partNumber:["Part No","Part Number","Item Code","Item No","P/N","Stock Code","Material Code"],
    description:["Description","Item Description","Part Name","Material Name"],
    manufacturer:["Make","Manufacturer","Brand"],
    quantity:["Qty","Quantity","Stock","Balance","Closing Stock","Available Stock"],
    price:["Rate","Cost","Price","Unit Price"],category:["Category"],specifications:["Specs"]
  })) for (const label of labels) assert.equal(heading(label),field);
  assert.ok(mappingIssue([{field:"quantity"},{field:"quantity"}]));
});
test("poor lighting and handwriting simulations flag uncertain or missing confidence",()=>{
  for (const score of [null,.43]) {
    const t=extractTable([...fixture([["Part No","Stock"]]),token("X45",0,48,score),token("7",200,48)]);
    assert.equal(reviewRows(t)[0].uncertain,true);
    assert.equal(t.rows[0].selected,false);
    assert.equal(t.rows[0].cells[0].boxes.length,1);
  }
});
test("look-alikes are never substituted and malformed quantities are blocked",()=>{
  const rows=reviewRows(extractTable(fixture([["Stock Code","Balance"],["0012","8"],["OO12","3"],["ABC","O8"]])));
  assert.ok(rows.every(row=>row.uncertain));
  assert.equal(rows[1].values.partNumber,"OO12");
  assert.deepEqual(rows[2].errors,["Check quantity"]);
});
test("duplicates remain visible and only selected corrected rows are serialized",()=>{
  const table=extractTable(fixture([["Brand","Stock","Item Code"],['A, "B"',"7","0012"],["NTN","6","0012"]]));
  assert.ok(reviewRows(table)[1].duplicate);
  assert.throws(()=>reviewedCsv(table,{}));
  table.rows[0].cells[1].value="9";
  table.rows[0].selected=true;
  const csv=reviewedCsv(table,{name:"register.png",sha256:"hash"});
  assert.ok(csv.includes('"0012","9"'));
  assert.ok(csv.includes('"A, ""B"""'));
  assert.ok(csv.includes('""original"":""7""'));
  assert.ok(!csv.includes("NTN"));
});
test("blank page, missing geometry and malformed specifications fail safely",()=>{
  assert.throws(()=>extractTable([]));
  assert.throws(()=>extractTable([{text:"No box"}]));
  const rows=reviewRows(extractTable(fixture([["Qty","SKU","Specifications"],["12","AX12","unmapped"]])));
  assert.ok(rows[0].errors.length);
});
