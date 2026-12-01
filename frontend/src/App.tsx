import { useEffect, useState } from 'react';
import type { Assessment, Card } from './api';
import { TabBar, Toast } from './components/ui';
import { Account, Admin } from './screens/Account';
import { Check } from './screens/Check';
import { Drill } from './screens/Drill';
import { CardDetail, Feed } from './screens/Feed';
import { Golden } from './screens/Golden';
import { Home } from './screens/Home';
import { Login } from './screens/Login';
import { Onboarding, ProfileResult } from './screens/Onboarding';
import { Reels } from './screens/Reels';
import { Result } from './screens/Result';
import { Transfer } from './screens/Transfer';
import { FOCUS, useApp } from './store';

export default function App() {
  const { screen, booting, boot, refreshMe, go } = useApp();
  const [assessment, setAssessment] = useState<Assessment | null>(null);
  const [card, setCard] = useState<Card | null>(null);

  useEffect(() => { boot(); }, [boot]);

  let view;
  switch (screen) {
    case 'login': view = <Login />; break;
    case 'onboarding': view = <Onboarding onDone={(a) => { setAssessment(a); refreshMe(); }} />; break;
    case 'profile': view = <ProfileResult a={assessment} />; break;
    case 'home': view = <Home onOpenCard={setCard} />; break;
    case 'feed': view = <Feed onOpenCard={setCard} />; break;
    case 'check': view = <Check />; break;
    case 'result': view = <Result onOpenCard={setCard} />; break;
    case 'golden': view = <Golden />; break;
    case 'drill': view = <Drill />; break;
    case 'account': view = <Account onRedoProfile={() => go('onboarding')} />; break;
    case 'admin': view = <Admin />; break;
    case 'transfer': view = <Transfer />; break;
    case 'reels': view = <Reels onOpenCard={setCard} />; break;
  }

  return (
    <div className="phone">
      <div className={`screen ${!booting && !FOCUS.includes(screen) ? 'has-tabs' : ''}`}>
        <div className="statusbar" aria-hidden="true"><span className="tabular">9:41</span><i /></div>
        {booting ? null : <div key={screen} className="contents">{view}</div>}
        {card && <CardDetail card={card} onClose={() => setCard(null)} />}
        {!booting && !FOCUS.includes(screen) && <TabBar />}
        <Toast />
      </div>
    </div>
  );
}
