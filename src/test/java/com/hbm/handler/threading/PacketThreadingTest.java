package com.hbm.handler.threading;

import com.hbm.config.GeneralConfig;
import com.hbm.extprop.HbmLivingProps;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.packet.threading.PrecompiledPacket;
import com.hbm.packet.threading.ThreadedPacket;
import com.hbm.packet.toclient.ExtPropPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class PacketThreadingTest {
	private final boolean enabled = GeneralConfig.enablePacketThreading;
	private final boolean triggered = PacketThreading.hasTriggered;
	private final boolean bypass = GeneralConfig.packetThreadingErrorBypass;

	@Before
	public void setup() {
		GeneralConfig.enablePacketThreading = true;
		GeneralConfig.packetThreadingErrorBypass = false;
		PacketThreading.hasTriggered = false;
	}

	@After
	public void reset() {
		PacketThreading.waitUntilThreadFinished();
		GeneralConfig.enablePacketThreading = enabled;
		GeneralConfig.packetThreadingErrorBypass = bypass;
		PacketThreading.hasTriggered = triggered;
	}

	@Test
	public void playerSyncDoesNotNeedAnIdleWorkerAndKeepsWireData() {
		HbmLivingProps living = new HbmLivingProps(null);
		HbmPlayerProps player = new HbmPlayerProps(null);
		living.fire = 73;
		player.shield = 13.5F;
		player.reputation = 42;
		player.enableHUD = false;
		ExtPropPacket packet = new ExtPropPacket(living, player);
		ByteBuf expected = Unpooled.buffer();
		ByteBuf wire = Unpooled.buffer();
		try {
			packet.toBytes(expected);
			ByteBuf captured = packet.getCompiledBuffer();
			PacketThreading.dispatch(packet, () -> wire.writeBytes(packet.getCompiledBuffer()));
			assertTrue(PacketThreading.futureList.isEmpty());
			assertEquals(0, captured.refCnt());
			assertEquals(expected, wire);
			HbmLivingProps target = new HbmLivingProps(null);
			HbmPlayerProps client = new HbmPlayerProps(null);
			target.deserialize(wire);
			client.deserialize(wire);
			assertEquals(73, target.fire);
			assertEquals(13.5F, client.shield, 0F);
			assertEquals(42, client.reputation);
			assertFalse(client.enableHUD);
			assertFalse(wire.isReadable());
		} finally {
			wire.release();
			expected.release();
		}
	}

	@Test
	public void queuedPacketsStayOrderedAndNeverReadLiveStateAgain() throws Exception {
		CountedSnapshot earlier = new CountedSnapshot();
		CountedPlayer player = new CountedPlayer();
		ByteBuf wire = Unpooled.buffer();
		try {
			// Hold the same lock used by the channel while both packets enter the queue.
			PacketThreading.lock.lock();
			try {
				PacketThreading.dispatch(earlier, () -> wire.writeBytes(earlier.getCompiledBuffer()));
				PacketThreading.dispatch(player, () -> wire.writeBytes(player.getCompiledBuffer()));
				player.value = 99;
				assertEquals(2, PacketThreading.futureList.size());
				assertFalse(wire.isReadable());
			} finally {
				PacketThreading.lock.unlock();
			}
			PacketThreading.futureList.get(1).get(5, TimeUnit.SECONDS);
			PacketThreading.waitUntilThreadFinished();
			assertEquals(7, wire.readInt());
			assertEquals(8, wire.readInt());
			assertFalse(wire.isReadable());
			assertEquals(1, earlier.calls);
			assertEquals(1, player.calls);
			assertEquals(0, earlier.buffer.refCnt());
			assertEquals(0, player.buffer.refCnt());
		} finally {
			wire.release();
		}
	}

	@Test
	public void disabledAndFallbackDispatchStillSendExactlyOnce() {
		for(boolean enabled : new boolean[]{false, true}) {
			GeneralConfig.enablePacketThreading = enabled;
			PacketThreading.hasTriggered = enabled;
			CountedSnapshot packet = new CountedSnapshot();
			PacketThreading.dispatch(packet, () -> assertEquals(7, packet.getCompiledBuffer().readInt()));
			assertTrue(PacketThreading.futureList.isEmpty());
			assertEquals(1, packet.calls);
			assertEquals(0, packet.buffer.refCnt());
		}
	}

	@Test
	public void failedSendReleasesSnapshotAndChannelLock() {
		GeneralConfig.enablePacketThreading = false;
		CountedPlayer packet = new CountedPlayer();
		try {
			PacketThreading.dispatch(packet, () -> { throw new IllegalStateException("test send"); });
			fail("missing send failure");
		} catch(IllegalStateException expected) {
			assertEquals("test send", expected.getMessage());
		}
		assertFalse(PacketThreading.lock.isLocked());
		assertEquals(1, packet.calls);
		assertEquals(0, packet.buffer.refCnt());
	}

	@Test
	public void lazyPacketCleanupDoesNotSerializeUnsentData() {
		ThreadedPacket lazy = new ThreadedPacket() {
			@Override public void fromBytes(ByteBuf buf) {}
			@Override public void toBytes(ByteBuf buf) { fail("unexpected encode"); }
		};
		lazy.releaseCompiledBuffer();
	}

	private static final class CountedSnapshot extends PrecompiledPacket {
		ByteBuf buffer;
		int calls;
		@Override public void fromBytes(ByteBuf buf) {}
		@Override public void toBytes(ByteBuf buf) {
			calls++;
			buffer = buf;
			buf.writeInt(7);
		}
	}

	private static final class CountedPlayer extends ExtPropPacket {
		ByteBuf buffer;
		int calls;
		int value = 8;
		@Override public void toBytes(ByteBuf buf) {
			calls++;
			buffer = buf;
			buf.writeInt(value);
		}
	}
}
