import {describe, expect, it} from 'vitest';
import {categoryKey, CategorySettings, suggestCategory} from './category-preferences.service';

function history(percent = 100, count = 3): CategorySettings {
  return {
    automatic: true, entries: [{
      name: 'biedronka', rule: false, count, choices: [
        {category: 'FOOD_GROCERIES', percent}, {category: 'FOOD_OTHER', percent: 25}
      ]
    }]
  };
}

describe('personal category suggestions', () => {
  it('handles punctuation, Polish letters, dates, context and typos', () => {
    expect(categoryKey('ŁÓDŹ 28.12')).toBe('lodz');
    expect(suggestCategory('Zakupy BIEDRONKA Warszawa', history())?.automatic).toBe(true);
    expect(suggestCategory('Biedronak', history())?.categories[0].subCategory).toBe('Artykuły spożywcze');
    expect(suggestCategory('Biedronak', history())?.automatic).toBe(false);
  });

  it('requires three choices and respects thresholds and manual mode', () => {
    expect(suggestCategory('Biedronka', history(100, 2))?.automatic).toBe(false);
    expect(suggestCategory('Biedronka', history(90))?.automatic).toBe(true);
    expect(suggestCategory('Biedronka', history(89))?.automatic).toBe(false);
    expect(suggestCategory('Biedronka', history(60))?.categories).toHaveLength(1);
    expect(suggestCategory('Biedronka', history(30))?.categories).toHaveLength(2);
    expect(suggestCategory('Biedronka', history(29))).toBeUndefined();
    expect(suggestCategory('Biedronka', {...history(), automatic: false})?.automatic).toBe(false);
  });

  it('prioritizes rules and falls back to dictionary suggestions only', () => {
    const data = history();
    data.entries.push({
      name: 'zakupy biedronka',
      rule: true,
      count: 0,
      choices: [{category: 'HOME_OTHER', percent: 100}]
    });
    expect(suggestCategory('Zakupy Biedronka', data)?.categories[0].mainCategory).toBe('Dom');
    expect(suggestCategory('Pizza', data)?.automatic).toBe(false);
  });
});
