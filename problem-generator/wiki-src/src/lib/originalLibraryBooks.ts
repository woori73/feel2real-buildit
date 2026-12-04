const middleEnglishPublishers = [
  'NE능률(김기택)', 'YBM(김은형)', 'YBM(박준언)', '동아(윤정미)', '동아(이병민)',
  '미래엔(문영인)', '비상(황종배)', '지학사(송미정)', '천재(소영순)', '천재(이상기)',
]
const commonEnglishPublishers = [
  'NE능률(민병천)', 'NE능률(오선영)', 'YBM(김은형)', 'YBM(박준언)', '동아(이병민)',
  '미래엔(김성연)', '비상(홍민표)', '지학사(신상근)', '천재(강상구)', '천재(조수경)',
]
const highEnglishPublishers = [
  'NE능률(오선영)', 'YBM(박준언)', '동아(박용예)', '미래엔(김성연)',
  '비상(홍민표)', '지학사(신상근)', '천재(강상구)', '천재(조수경)',
]

// Shelf labels are bibliographic metadata. An empty shelf carries no document.
export const textbookShelves: Record<string, readonly string[]> = {
  '영어:중1': middleEnglishPublishers,
  '영어:중2': middleEnglishPublishers,
  '영어:고1': ['공통영어1', '공통영어2'].flatMap(course => commonEnglishPublishers.map(publisher => `${course} · ${publisher}`)),
  '영어:고2': ['영어Ⅰ', '영어Ⅱ'].flatMap(course => highEnglishPublishers.map(publisher => `${course} · ${publisher}`)),
  '수학:중1': ['수학 1 · 동아출판(강옥기)', '수학 1 · 천재교과서(김동재)', '수학 1 · 천재교과서(김화경)'],
}
