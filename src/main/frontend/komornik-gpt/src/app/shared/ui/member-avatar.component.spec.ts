import {TestBed} from '@angular/core/testing';
import {OverlayContainer} from '@angular/cdk/overlay';
import {expect, it} from 'vitest';
import {MemberAvatarComponent} from './member-avatar.component';

it('shows two contact lines and closes on a second click or an outside click', () => {
  const fixture = TestBed.createComponent(MemberAvatarComponent);
  const member = {id: 2, name: 'Jane', surname: 'Smith', username: 'jane', email: 'jane@example.org'};
  fixture.componentRef.setInput('member', member);
  fixture.detectChanges();
  const button: HTMLButtonElement = fixture.nativeElement.querySelector('button');
  const overlay = TestBed.inject(OverlayContainer).getContainerElement();
  button.click();
  fixture.detectChanges();
  expect(overlay.querySelector('strong')?.textContent).toBe('Jane Smith');
  expect(overlay.querySelector('span')?.textContent).toBe(member.email);
  button.click();
  fixture.detectChanges();
  expect(overlay.querySelector('.contact')).toBeNull();

  fixture.componentRef.setInput('member', {...member, email: null});
  button.click();
  fixture.detectChanges();
  expect(overlay.querySelector('span')?.textContent).toBe('Brak adresu e-mail');
  document.body.click();
  fixture.detectChanges();
  expect(overlay.querySelector('.contact')).toBeNull();
});
