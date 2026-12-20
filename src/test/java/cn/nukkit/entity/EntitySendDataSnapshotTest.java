package cn.nukkit.entity;

import cn.nukkit.Player;
import cn.nukkit.entity.data.EntityMetadata;
import cn.nukkit.entity.data.EntityMetadataController;
import cn.nukkit.network.protocol.DataPacket;
import cn.nukkit.network.protocol.ProtocolInfo;
import cn.nukkit.network.protocol.SetEntityDataPacket;
import cn.nukkit.network.protocol.types.PropertySyncData;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EntitySendDataSnapshotTest {

    @Test
    void viewersShareOneSnapshotDetachedFromEntityMetadata() throws Exception {
        Entity entity = mockEntity();
        EntityMetadataController controller = new EntityMetadataController();
        attachController(entity, controller);
        EntityMetadata source = controller.getDataProperties(ProtocolInfo.CURRENT_PROTOCOL);
        source.putLong(Entity.DATA_FLAGS, 7L)
                .putString(Entity.DATA_NAMETAG, "name");
        doReturn(new PropertySyncData(new int[0], new float[0])).when(entity).propertySyncData();

        List<SetEntityDataPacket> sent = new ArrayList<>();
        Player[] viewers = new Player[3];
        for (int i = 0; i < viewers.length; i++) {
            viewers[i] = mock(Player.class);
            viewers[i].protocol = ProtocolInfo.CURRENT_PROTOCOL;
            doAnswer(a -> {
                sent.add((SetEntityDataPacket) a.getArgument(0, DataPacket.class));
                return true;
            }).when(viewers[i]).dataPacket(any(DataPacket.class));
        }

        entity.sendData(viewers);

        assertEquals(3, sent.size());
        EntityMetadata snapshot = sent.get(0).metadata;
        assertNotSame(source, snapshot);
        for (SetEntityDataPacket pk : sent) {
            assertEquals(42, pk.eid);
            assertSame(snapshot, pk.metadata);
            assertEquals(7L, pk.metadata.getLong(Entity.DATA_FLAGS));
            assertEquals("name", pk.metadata.getString(Entity.DATA_NAMETAG));
        }

        // clone() is a shallow map copy: replacing an entry on either side stays invisible to the
        // other, while the shared EntityData values themselves are not isolated
        source.putString(Entity.DATA_NAMETAG, "renamed");
        assertEquals("name", snapshot.getString(Entity.DATA_NAMETAG));
        snapshot.putLong(Entity.DATA_FLAGS, 0L);
        assertEquals(7L, source.getLong(Entity.DATA_FLAGS));
    }

    @Test
    void noViewersSkipsPacketBuild() throws Exception {
        Entity entity = mockEntity();
        attachController(entity, new EntityMetadataController());
        doThrow(new AssertionError("propertySyncData must not run without viewers"))
                .when(entity).propertySyncData();

        assertDoesNotThrow(() -> entity.sendData(Player.EMPTY_ARRAY));
    }

    private static Entity mockEntity() {
        Entity entity = mock(Entity.class, CALLS_REAL_METHODS);
        entity.id = 42;
        return entity;
    }

    private static void attachController(Entity entity, EntityMetadataController controller) throws Exception {
        Field field = Entity.class.getDeclaredField("dataPropertiesController");
        field.setAccessible(true);
        field.set(entity, controller);
    }
}
