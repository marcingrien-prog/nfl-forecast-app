package pl.nflforecastlab;

import java.util.HashSet;
import org.junit.Test;
import static org.junit.Assert.*;

public class UniformIndexTest {
    @Test public void allClubsHaveDistinctHomeAndRoadKits(){
        HashSet<Integer> used=new HashSet<>();
        for(String[] conference:Playoff.DIVISIONS)for(String division:conference)for(String team:division.split(" ")){
            int away=UniformIndex.cell(team,true),home=UniformIndex.cell(team,false);
            assertTrue(away>=0 && home<9*8);
            assertEquals(0,away%2);
            assertEquals(away+1,home);
            assertTrue(used.add(away));
            assertTrue(used.add(home));
        }
        assertEquals(64,used.size());
    }

    @Test public void archiveAliasesKeepTheSideAndUnknownTeamsStayBlank(){
        for(boolean side:new boolean[]{false,true}){
            for(String pair:new String[]{"LAR LA","WSH WAS","OAK LV","SD LAC","STL LA"}){
                String[] names=pair.split(" ");
                assertEquals(UniformIndex.cell(names[1],side),UniformIndex.cell(names[0],side));
            }
            assertEquals(-1,UniformIndex.cell(null,side));
            assertEquals(-1,UniformIndex.cell("TBD",side));
        }
    }
}
