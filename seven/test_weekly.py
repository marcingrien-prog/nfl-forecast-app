"""Offline regression tests for fixture coverage and the pre-kickoff freeze."""
import copy,json,tempfile,unittest
from datetime import datetime, timezone
from pathlib import Path
from unittest.mock import patch
import weekly

def utc(day,hour):
    return datetime(2026,12,day,hour,tzinfo=timezone.utc)

def fixture(gid,day,hour):
    return {'game_id':gid,'away_team':gid.split('_')[2],'home_team':gid.split('_')[3],
            'season':2026,'week':15,'game_type':'REG','gameday':f'2026-12-{day:02}',
            'gametime':f'{hour-5:02}:00','home_score':'','away_score':'',
            'kickoff_utc':utc(day,hour).isoformat()}

class Freeze(unittest.TestCase):
    def setUp(self):
        temp=tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        loc=patch.object(weekly,'D',Path(temp.name))
        loc.start()
        self.addCleanup(loc.stop)
        self.t0=utc(17,12)
        self.t1=utc(18,19)
        self.t2=utc(20,21)
        self.path=weekly.D/'ballots'/'2026_15.json'
        self.games=[fixture('2026_15_AA_BB',18,19),fixture('2026_15_CC_DD',20,21)]
        self.all={'season':2026,'week':15,'games':copy.deepcopy(self.games)}
        self.tail={'season':2026,'week':15,'games':copy.deepcopy(self.games[1:])}
        self.ids=[g['game_id'] for g in self.games]
        self.votes={i:dict(game_id=i,**{k:i.split('_')[2] for k in weekly.KEYS}) for i in self.ids}

    def save(self,at):
        return weekly.save(self.path,self.votes,self.all,self.games,2026,15,at)

    def test_frozen_superset(self):
        self.assertEqual(self.save(self.t0),2)
        original=self.path.read_bytes()
        self.assertIsNone(weekly.plan(self.tail,self.t1))
        self.assertEqual(original,self.path.read_bytes())
        with self.assertRaises(FileExistsError):self.save(self.t1)

    def test_unexpected_pair_on_frozen_week(self):
        self.save(self.t0)
        self.tail['games']=[fixture('2026_15_CC_EE',20,21)]
        with self.assertRaises(ValueError):weekly.plan(self.tail,self.t1)

    def test_private_mobile_package_matches_future_games_only(self):
        self.assertEqual(self.save(self.t1),1)
        package=json.loads((self.path.parent/'mobile'/self.path.name).read_text())
        self.assertEqual(package['kind'],'splot_private_v1')
        self.assertEqual(package['recorded_utc'],self.t1.isoformat())
        self.assertEqual(package['entries'],{self.ids[1]:dict(
            kickoff_utc=weekly.kickoff(self.games[1]).isoformat(), votes=self.votes[self.ids[1]])})

    def test_partial_after_thursday(self):
        self.games[0].update(home_score='24',away_score='7')
        self.assertEqual(weekly.plan(self.tail,self.t1)[2],{self.ids[1]})
        self.assertEqual(weekly.remaining(self.tail,self.games,2026,15,self.t1),{self.ids[1]})
        self.assertEqual(weekly.save(self.path,self.votes,self.tail,self.games,2026,15,self.t1),1)
        self.assertEqual(set(json.loads(self.path.read_text())),{self.ids[1]})

    def test_missing_future_game(self):
        with self.assertRaises(ValueError):weekly.remaining(self.tail,self.games,2026,15,self.t0)

    def test_freeze_filters_again_at_kickoff(self):
        self.assertEqual(weekly.plan(self.all,self.t0)[2],set(self.ids))
        self.assertEqual(self.save(self.t1),1)
        self.assertNotIn(self.ids[0],json.loads(self.path.read_text()))

    def test_after_last_kick(self):
        self.assertIsNone(weekly.plan(self.all,self.t2))
        self.assertEqual(self.save(self.t2),0)
        self.assertFalse(self.path.exists())

    def test_corrupt_ballot(self):
        self.votes[self.ids[1]]['v12']='XX'
        with self.assertRaises(ValueError):self.save(self.t0)
        self.assertFalse(self.path.exists())

    def test_change_in_time(self):
        self.tail['games'][0]['kickoff_utc']=utc(20,20).isoformat()
        with self.assertRaises(ValueError):weekly.remaining(self.tail,self.games,2026,15,self.t1)

    def test_duplicate_bad_teams_and_postseason(self):
        self.tail['games']*=2
        with self.assertRaises(ValueError):weekly.plan(self.tail,self.t0)
        self.all['games'][0]['away_team']='YY'
        with self.assertRaises(ValueError):weekly.plan(self.all,self.t0)
        self.all['games'][0]['game_type']='WC'
        self.assertIsNone(weekly.plan(self.all,self.t0))

    def test_retry_early_and_report_late(self):
        missing={'pbp':set(),'snaps':{'prior_game'}}
        self.assertTrue(weekly.wait_for_data(self.all,missing,self.t0))
        with self.assertRaisesRegex(ValueError,'12 hours'):
            weekly.wait_for_data(self.all,missing,utc(18,7))
        self.assertFalse(weekly.wait_for_data(self.all,{'pbp':set(),'snaps':set()},utc(18,8)))
        self.assertFalse(self.path.exists())

    def test_partial_round_alert_uses_next_kickoff(self):
        missing={'scores':{'prior_game'}}
        self.assertTrue(weekly.wait_for_data(self.all,missing,self.t1))
        with self.assertRaisesRegex(ValueError,'scores'):
            weekly.wait_for_data(self.all,missing,utc(20,18))

    def test_score_already_present(self):
        self.games[1]['home_score']='0'
        with self.assertRaises(ValueError):self.save(self.t0)

if __name__=='__main__':unittest.main()
