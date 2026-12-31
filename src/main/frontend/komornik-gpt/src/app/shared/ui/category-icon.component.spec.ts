import {TestBed} from '@angular/core/testing';
import {expect, it} from 'vitest';
import {categoryToEnumValue, EXPENSE_CATEGORIES} from '../../core/models/expense-category.model';
import {CategoryIconComponent} from './category-icon.component';
import {categoryPaths} from './category-paths';

it('renders a distinct local icon for every category and a fallback for missing data', () => {
  const fixture = TestBed.createComponent(CategoryIconComponent);
  const path = () => fixture.nativeElement.querySelector('svg path').getAttribute('d');
  fixture.detectChanges();
  expect(path()).toBe(categoryPaths['NO_CATEGORY_GENERAL']);
  const icons = new Set<string>();
  for (const category of EXPENSE_CATEGORIES) {
    fixture.componentRef.setInput('category', category);
    fixture.detectChanges();
    expect(path()).toBe(categoryPaths[categoryToEnumValue(category)]);
    icons.add(path());
  }
  expect(icons.size).toBe(EXPENSE_CATEGORIES.length);
  fixture.componentRef.setInput('main', true);
  fixture.detectChanges();
  expect(path()).toBe(categoryPaths[categoryToEnumValue(EXPENSE_CATEGORIES.at(-1)!).split('_')[0]]);
});
